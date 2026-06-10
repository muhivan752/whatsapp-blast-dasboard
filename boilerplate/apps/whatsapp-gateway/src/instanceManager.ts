import makeWASocket, {
  DisconnectReason,
  useMultiFileAuthState,
  WAConnectionState,
  delay,
  WAMessage,
  proto
} from '@whiskeysockets/baileys';
import { Boom } from '@hapi/boom';
import { EventEmitter } from 'events';
import { PrismaClient } from '@prisma/client';
import { usePrismaAuthState } from './authState';
import logger from 'pino'; // Standard logging library used by Baileys

export class WhatsappConnection extends EventEmitter {
  private socket: any = null;
  private prisma: PrismaClient;
  private instanceId: string;
  private qrCode: string | null = null;
  private isReconnecting = false;

  constructor(prisma: PrismaClient, instanceId: string) {
    super();
    this.prisma = prisma;
    this.instanceId = instanceId;
  }

  /**
   * Initializes Baileys connection socket with advanced scale-out and memory optimizations.
   */
  public async initialize(): Promise<void> {
    try {
      this.emit('status', 'INITIALIZING');
      
      // Load stateless Postgres authentication session
      const { state, saveCreds } = await usePrismaAuthState(this.prisma, this.instanceId);

      this.socket = makeWASocket({
        auth: state,
        printQRInTerminal: false,
        logger: logger({ level: 'silent' }) as any,
        
        // Memory Optimization Directives
        syncFullHistory: false,
        downloadHistory: false,
        markOnlineOnConnect: true,
        
        // Keep-alive retry configurations
        keepAliveIntervalMs: 30000,
        connectTimeoutMs: 60000,
        getMessage: async (key) => {
          // Implement standard historical store check to prevent "Waiting for message" decrypt failures
          return proto.Message.fromObject({});
        }
      });

      // Bind Save Credentials hooks
      this.socket.ev.on('creds.update', saveCreds);

      // Bind Connection Updates
      this.socket.ev.on('connection.update', async (update: any) => {
        const { connection, lastDisconnect, qr } = update;

        if (qr) {
          this.qrCode = qr;
          this.emit('qr', qr);
        }

        if (connection === 'connecting') {
          this.emit('status', 'AUTHENTICATING');
        }

        if (connection === 'open') {
          this.qrCode = null;
          this.isReconnecting = false;
          
          const phone = this.socket.user?.id ? this.socket.user.id.split(':')[0] : null;
          
          await this.prisma.whatsappInstance.update({
            where: { id: this.instanceId },
            data: { status: 'CONNECTED', phone }
          });

          this.emit('status', 'CONNECTED');
          this.emit('open');
        }

        if (connection === 'close') {
          const shouldReconnect = (lastDisconnect?.error as Boom)?.output?.statusCode !== DisconnectReason.loggedOut;
          
          await this.prisma.whatsappInstance.update({
            where: { id: this.instanceId },
            data: { status: 'DISCONNECTED' }
          });

          this.emit('status', 'DISCONNECTED');
          
          if (shouldReconnect && !this.isReconnecting) {
            this.isReconnecting = true;
            const retryDelay = lastDisconnect?.error ? 5000 : 1000;
            setTimeout(() => this.initialize(), retryDelay);
          }
        }
      });

      // Bind Incoming Message Priority checking (Triggers rate limiter pausing for humanized interleaving)
      this.socket.ev.on('messages.upsert', async (m: { messages: WAMessage[]; type: any }) => {
        if (m.type === 'notify') {
          for (const msg of m.messages) {
            if (!msg.key.fromMe) {
              const sender = msg.key.remoteJid;
              this.emit('incoming_message', { sender, message: msg });
            }
          }
        }
      });

    } catch (err: any) {
      this.emit('error', err);
      this.emit('status', 'DISCONNECTED');
    }
  }

  /**
   * Spintax Utility Parser: Parses message variations to maintain healthy message variety.
   * Format Example: "{Halo|Selamat Pagi} {Sdr|Bpk/Ibu} [Nama]"
   */
  public parseSpintax(text: string, placeholders: { [key: string]: string } = {}): string {
    let replacedText = text;

    // First replace exact matching key-value placeholders (e.g. [Nama] -> "John")
    for (const key of Object.keys(placeholders)) {
      replacedText = replacedText.replace(new RegExp(`\\[${key}\\]`, 'g'), placeholders[key]);
    }

    // Solve Spintax curly bracket expressions: {word1|word2|word3}
    const spintaxPattern = /\{([^{}]+)\}/g;
    while (spintaxPattern.test(replacedText)) {
      replacedText = replacedText.replace(spintaxPattern, (match, wordsGroup) => {
        const words = wordsGroup.split('|');
        const randomIndex = Math.floor(Math.random() * words.length);
        return words[randomIndex];
      });
    }

    return replacedText;
  }

  /**
   * Calculates random delay modeled around a Gaussian (normal) distribution.
   * Avoids predictable intervals to dodge Whatsapp ban algorithms.
   */
  public calculateGaussianDelay(minSec = 15, maxSec = 45): number {
    const mean = (minSec + maxSec) / 2;
    const standardDeviation = (maxSec - minSec) / 6; // Accounts for 99.7% confidence intervals

    let u = 0, v = 0;
    while (u === 0) u = Math.random(); // Converting to interval (0,1)
    while (v === 0) v = Math.random();
    
    // Box-Muller transform
    const num = Math.sqrt(-2.0 * Math.log(u)) * Math.cos(2.0 * Math.PI * v);
    let delaySec = num * standardDeviation + mean;

    // Hard bounds clamping
    if (delaySec < minSec) delaySec = minSec;
    if (delaySec > maxSec) delaySec = maxSec;

    return Math.floor(delaySec * 1000); // returns milliseconds
  }

  /**
   * Sends a highly optimized single message with robust anti-banned human simulation wrappers.
   */
  public async sendBroadcastMessage(
    receiverJid: string,
    rawTemplate: string,
    placeholders: { [key: string]: string } = {},
    customConfig?: { minDelay?: number; maxDelay?: number; presenceDelayPerCharMs?: number }
  ): Promise<any> {
    if (!this.socket || this.isReconnecting) {
      throw new Error('Baileys socket offline or reconnecting.');
    }

    const compiledText = this.parseSpintax(rawTemplate, placeholders);
    const delayPerChar = customConfig?.presenceDelayPerCharMs || 50;

    // Human Presence Phase 1: Signal "Presence: Composing"
    const composingDuration = Math.max(2000, compiledText.length * delayPerChar); // Min 2 seconds presence
    await this.socket.sendPresenceUpdate('composing', receiverJid);
    
    // Simulate natural typing duration
    await delay(composingDuration);

    // Stop composing right before triggering delivery
    await this.socket.sendPresenceUpdate('paused', receiverJid);

    // Dispatch message to Baileys Engine
    const result = await this.socket.sendMessage(receiverJid, { text: compiledText });

    // Anti-Banned Phase 2: Gaussian randomized post-message delay (to prevent immediate consecutive bursts)
    const jitterDelay = this.calculateGaussianDelay(
      customConfig?.minDelay || 15,
      customConfig?.maxDelay || 45
    );
    
    await delay(jitterDelay);

    return { result, compiledText, postDelayAppliedMs: jitterDelay };
  }

  public getSocket() {
    return this.socket;
  }

  public getQrCodeState() {
    return this.qrCode;
  }
}
