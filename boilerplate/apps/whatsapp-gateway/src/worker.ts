import { Worker, Job, Queue } from 'bullmq';
import { PrismaClient } from '@prisma/client';
import { WhatsappConnection } from './instanceManager';

interface MessageBlastJobPayload {
  campaignId: string;
  messageLogId: string;
  receiverNumber: string; // E.164, e.g. "62821334455"
  messageTemplate: string;
  placeholders: { [key: string]: string };
}

export class WhatsappCampaignWorker {
  private prisma: PrismaClient;
  private redisConnectionString: string;
  private worker: Worker<MessageBlastJobPayload>;
  private activeInstances: Map<string, WhatsappConnection> = new Map();
  private priorityIncomingInterleaving: Map<string, number> = new Map(); // tracks last incoming message timestamps to trigger pauses
  private roundRobinCounter = 0;

  constructor(prisma: PrismaClient, redisConnectionString: string) {
    this.prisma = prisma;
    this.redisConnectionString = redisConnectionString;

    // Build modern BullMQ Worker
    this.worker = new Worker<MessageBlastJobPayload>(
      'whatsapp-blast-queue',
      async (job: Job<MessageBlastJobPayload>) => {
        return this.processJob(job);
      },
      {
        connection: { url: redisConnectionString },
        concurrency: 10, // Max concurrent instances running parallel queues
        limiter: {
          max: 1,
          duration: 1000 // Throttles jobs matching standard rate limiting configs
        }
      }
    );

    this.worker.on('failed', (job, err) => {
      console.error(`Job ID ${job?.id} failed with error: ${err.message}`);
    });
  }

  /**
   * Main Queue Consumer Core with dynamic Round-Robin routing and failover mechanics
   */
  private async processJob(job: Job<MessageBlastJobPayload>): Promise<void> {
    const { campaignId, messageLogId, receiverNumber, messageTemplate, placeholders } = job.data;
    const receiverJid = `${receiverNumber.replace('+', '')}@s.whatsapp.net`;

    // 1. Fetch Campaign configuration
    const campaign = await this.prisma.campaign.findUnique({
      where: { id: campaignId },
      include: { whatsappInstance: true }
    });

    if (!campaign) {
      throw new Error(`Campaign ID ${campaignId} not found. Job discarded.`);
    }

    // Check if the Campaign is paused or cancelled
    if (campaign.status === 'PAUSED') {
      throw new Error(`Campaign ID ${campaignId} is PAUSED. Queue processor skipped execution.`);
    }

    // 2. Fetch all healthy 'CONNECTED' instances for dynamic routing
    const connectedInstances = await this.prisma.whatsappInstance.findMany({
      where: {
        tenantId: campaign.tenantId,
        status: 'CONNECTED'
      }
    });

    if (connectedInstances.length === 0) {
      console.warn(`[Failover Router] No CONNECTED instances found for tenant ${campaign.tenantId}. Cannot blast.`);
      throw new Error(`No active WhatsApp instances found. All instances disconnected, banned, or initializing.`);
    }

    // 3. Round-Robin Distribution selection across healthy instances
    this.roundRobinCounter = (this.roundRobinCounter + 1) % Number.MAX_SAFE_INTEGER;
    const selectedInstance = connectedInstances[this.roundRobinCounter % connectedInstances.length];
    
    const instanceId = selectedInstance.id;
    const instance = selectedInstance;
    console.log(`[Dynamic Routing] Routing message log ${messageLogId} over ${instance.name} (ID: ${instanceId}) to ${receiverJid} (Round-Robin Count: ${this.roundRobinCounter})`);

    // 4. Multi-Device Safety - Interrupt Interleaving check
    // If a priority incoming message was detected within the past 2 minutes, hold the queue for 30s as a "Simulation Window"
    const lastIncomingTime = this.priorityIncomingInterleaving.get(instanceId) || 0;
    const now = Date.now();
    
    if (now - lastIncomingTime < 120000) { // Safety interleaving window: 2 minutes
      const timeRemaining = 120000 - (now - lastIncomingTime);
      console.log(`[Human Interleaving Trigger] Active conversation on Instance ${instanceId}. Auto-pausing blast for ${timeRemaining / 1000}s.`);
      await job.updateProgress(10); // Update BullMQ job progress to trace states
      
      // Postpone job execution by throwing rate-limit block for automatic retry
      throw new Error(`Priority conversation active on ${instance.name}. Interleaving pause applied. Retrying safe dispatch later.`);
    }

    // 5. Obtain or initialize the active Baileys Connection handle
    let connection = this.activeInstances.get(instanceId);
    if (!connection) {
      connection = new WhatsappConnection(this.prisma, instanceId);
      await connection.initialize();
      
      // Watch for priority incoming responses to dynamically trigger safe interleaving pauses
      connection.on('incoming_message', ({ sender }) => {
        console.log(`[Priority Interrupt Alert] New incoming text message from ${sender} on JID of ${instance.name}.`);
        this.priorityIncomingInterleaving.set(instanceId, Date.now());
      });

      this.activeInstances.set(instanceId, connection);
    }

    // Parse rate limit parameters set for this instance
    const rateLimit = typeof instance.rateLimitConfig === 'string'
      ? JSON.parse(instance.rateLimitConfig)
      : (instance.rateLimitConfig as any || { minDelay: 15, maxDelay: 45, presenceDelayPerCharMs: 50 });

    try {
      // 6. Update Db MessageLog status to ACTIVE/PENDING progress
      await this.prisma.messageLog.update({
        where: { id: messageLogId },
        data: { status: 'PENDING' }
      });

      // 7. Fire anti-ban simulation dispatch
      const blastReport = await connection.sendBroadcastMessage(
        receiverJid,
        messageTemplate,
        placeholders,
        {
          minDelay: rateLimit.minDelay,
          maxDelay: rateLimit.maxDelay,
          presenceDelayPerCharMs: rateLimit.presenceDelayPerCharMs
        }
      );

      // 8. DB Updates upon successful dispatch
      await this.prisma.$transaction([
        this.prisma.messageLog.update({
          where: { id: messageLogId },
          data: {
            status: 'SENT',
            body: blastReport.compiledText,
            sentAt: new Date()
          }
        }),
        this.prisma.campaign.update({
          where: { id: campaignId },
          data: {
            sentMessages: { increment: 1 }
          }
        })
      ]);

      console.log(`Successfully dispatched message log ${messageLogId} via ${instance.name}. Jitter offset of ${blastReport.postDelayAppliedMs}ms applied.`);

    } catch (sendError: any) {
      console.error(`Failed to send message ID ${messageLogId} via ${instance.name}:`, sendError);

      // 9. BAN / CONNECTION FAILOVER IDENTIFICATION
      const isConnectionDrop = sendError.message.includes('offline') || sendError.message.includes('reconnecting');
      const isSessionBanned = sendError.message.includes('401') || 
                              sendError.message.includes('403') || 
                              sendError.message.includes('419') || 
                              sendError.message.toLowerCase().includes('banned') || 
                              sendError.message.toLowerCase().includes('loggedout') || 
                              sendError.message.toLowerCase().includes('unauthorized') ||
                              sendError.message.toLowerCase().includes('not authenticated');

      if (isSessionBanned || isConnectionDrop) {
        const targetStatus = isSessionBanned ? 'BANNED' : 'DISCONNECTED';
        console.warn(`[FAILOVER REDIRECT] Mid-sending crash on instance ${instanceId}! Updating status in DB to ${targetStatus}...`);

        // a. Catch the error and immediately update the database status of that specific instance to 'DISCONNECTED' or 'BANNED'
        await this.prisma.whatsappInstance.update({
          where: { id: instanceId },
          data: { status: targetStatus }
        });

        // Clean up from memory/handles cache
        this.activeInstances.delete(instanceId);

        // b. Trigger failover mechanism: re-enqueue the failed job to the BullMQ queue
        console.log(`[FAILOVER ACTIVE] Re-enqueuing blast job for log ${messageLogId} to be picked up by surviving active node...`);
        const queue = new Queue('whatsapp-blast-queue', { connection: { url: this.redisConnectionString } });
        await queue.add('whatsapp-blast-job', job.data, {
          attempts: 3,
          backoff: {
            type: 'exponential',
            delay: 3000
          }
        });
        await queue.close();

        // Prepare message log to reflect failover status so operator can see it
        await this.prisma.messageLog.update({
          where: { id: messageLogId },
          data: {
            status: 'PENDING',
            errorMessage: `Failover triggered: Instance ${instance.name} was ${targetStatus.toLowerCase()} dynamically mid-dispatch. Re-enqueue active.`
          }
        });

        // c. Log the incident properly without crashing the entire queue process
        console.log(`[Failover Incident Logged] Instance ${instance.name} failed with context: ${sendError.message}. Safe retry successfully registered.`);
        return;
      }

      // Hard failure (invalid parameters or numbers) -> update db
      await this.prisma.$transaction([
        this.prisma.messageLog.update({
          where: { id: messageLogId },
          data: {
            status: 'FAILED',
            errorMessage: sendError.message
          }
        }),
        this.prisma.campaign.update({
          where: { id: campaignId },
          data: {
            failedMessages: { increment: 1 }
          }
        })
      ]);
    }
  }

  public async shutdown(): Promise<void> {
    await this.worker.close();
  }
}
