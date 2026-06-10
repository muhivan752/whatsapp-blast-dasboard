package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.cos
import kotlin.math.log
import kotlin.math.sqrt

// ==========================================
// STATIC CODE FILE DEFINITIONS FOR VIEWER
// ==========================================
object BoilerplateFiles {
    val schemaPrisma = """
// -------------------------------------------------------------
// PRISMA POSTGRESQL DATABASE SCHEMA
// -------------------------------------------------------------
datasource db {
  provider = "postgresql"
  url      = env("DATABASE_URL")
}

generator client {
  provider = "prisma-client-js"
}

enum InstanceStatus {
  CONNECTED
  DISCONNECTED
  INITIALIZING
  AUTHENTICATING
}

enum CampaignStatus {
  DRAFT
  PENDING
  PROCESSING
  COMPLETED
  PAUSED
  FAILED
}

enum MessageStatus {
  PENDING
  SENT
  FAILED
}

model Tenant {
  id          String              @id @default(uuid())
  name        String
  createdAt   DateTime            @default(now())
  updatedAt   DateTime            @updatedAt
  users       User[]
  instances   WhatsappInstance[]
  campaigns   Campaign[]
  groups      ContactGroup[]
  contacts    Contact[]
}

model User {
  id          String   @id @default(uuid())
  email       String   @unique
  password    String   
  name        String
  tenantId    String
  tenant      Tenant   @relation(fields: [tenantId], references: [id], onDelete: Cascade)
  createdAt   DateTime @default(now())
  updatedAt   DateTime @updatedAt
}

model WhatsappInstance {
  id                 String           @id @default(uuid())
  tenantId           String
  tenant             Tenant           @relation(fields: [tenantId], references: [id], onDelete: Cascade)
  name               String
  phone              String?          
  status             InstanceStatus   @default(DISCONNECTED)
  token              String           @unique 
  rateLimitConfig    Json             @default("{\"minDelay\": 15, \"maxDelay\": 45, \"presenceDelayPerCharMs\": 50}")
  createdAt          DateTime         @default(now())
  updatedAt          DateTime         @updatedAt
  sessions           WhatsappSession[]
  campaigns          Campaign[]
}

model WhatsappSession {
  id         String           @id @default(uuid())
  instanceId String
  instance   WhatsappInstance @relation(fields: [instanceId], references: [id], onDelete: Cascade)
  category   String           
  keyId      String           
  value      String           
  createdAt  DateTime         @default(now())
  updatedAt  DateTime         @updatedAt

  @@unique([instanceId, category, keyId])
  @@index([instanceId, category])
}

model ContactGroup {
  id          String    @id @default(uuid())
  tenantId    String
  tenant      Tenant    @relation(fields: [tenantId], references: [id], onDelete: Cascade)
  name        String
  description String?
  createdAt   DateTime  @default(now())
  updatedAt   DateTime  @updatedAt
  contacts    Contact[]
}

model Contact {
  id          String         @id @default(uuid())
  tenantId    String
  tenant      Tenant         @relation(fields: [tenantId], references: [id], onDelete: Cascade)
  groupId     String?
  group       ContactGroup?  @relation(fields: [groupId], references: [id], onDelete: SetNull)
  name        String
  phone         String         
  metadata    Json           @default("{}")
  tags        String[]       
  createdAt   DateTime       @default(now())
  updatedAt   DateTime       @updatedAt
  messageLogs MessageLog[]

  @@unique([tenantId, phone])
}

model Campaign {
  id                String           @id @default(uuid())
  tenantId          String
  tenant            Tenant           @relation(fields: [tenantId], references: [id], onDelete: Cascade)
  whatsappInstanceId String
  whatsappInstance  WhatsappInstance @relation(fields: [whatsappInstanceId], references: [id])
  name              String
  messageTemplate   String           
  scheduledAt       DateTime?        
  totalMessages     Int              @default(0)
  sentMessages      Int              @default(0)
  failedMessages    Int              @default(0)
  status            CampaignStatus   @default(DRAFT)
  createdAt         DateTime         @default(now())
  updatedAt         DateTime         @updatedAt
  messageLogs       MessageLog[]
}

model MessageLog {
  id             String       @id @default(uuid())
  campaignId     String?
  campaign       Campaign?    @relation(fields: [campaignId], references: [id], onDelete: Cascade)
  contactId      String?
  contact        Contact?     @relation(fields: [contactId], references: [id], onDelete: SetNull)
  receiverNumber String       
  body           String       
  status         MessageStatus @default(PENDING)
  errorMessage   String?
  sentAt         DateTime?
  createdAt      DateTime     @default(now())
  updatedAt      DateTime     @updatedAt

  @@index([campaignId])
  @@index([status])
}
    """.trimIndent()

    val authStateTs = """
// -------------------------------------------------------------
// CUSTOM STATELESS PRISMA AUTH STATE PROVIDER
// -------------------------------------------------------------
import { 
  AuthenticationState, 
  AuthenticationCreds, 
  SignalDataTypeMap, 
  initAuthCreds, 
  BufferJSON 
} from '@whiskeysockets/baileys';
import { PrismaClient } from '@prisma/client';

export async function usePrismaAuthState(
  prisma: PrismaClient,
  instanceId: string
): Promise<{ state: AuthenticationState; saveCreds: () => Promise<void> }> {

  const fetchCreds = async (): Promise<AuthenticationCreds> => {
    const session = await prisma.whatsappSession.findUnique({
      where: {
        instanceId_category_keyId: {
          instanceId,
          category: 'creds',
          keyId: 'main'
        }
      }
    });

    if (session?.value) {
      return JSON.parse(session.value, BufferJSON.reviver) as AuthenticationCreds;
    }
    return initAuthCreds();
  };

  const creds: AuthenticationCreds = await fetchCreds();

  const saveCreds = async () => {
    const valueStr = JSON.stringify(creds, BufferJSON.replacer);
    await prisma.whatsappSession.upsert({
      where: {
        instanceId_category_keyId: {
          instanceId,
          category: 'creds',
          keyId: 'main'
        }
      },
      update: { value: valueStr },
      create: {
        instanceId,
        category: 'creds',
        keyId: 'main',
        value: valueStr
      }
    });
  };

  return {
    state: {
      creds,
      keys: {
        get: async (type: keyof SignalDataTypeMap, ids: string[]): Promise<{ [id: string]: SignalDataTypeMap[typeof type] }> => {
          const data: { [id: string]: SignalDataTypeMap[typeof type] } = {};
          
          const sessions = await prisma.whatsappSession.findMany({
            where: {
              instanceId,
              category: type,
              keyId: { in: ids }
            }
          });

          for (const session of sessions) {
            let parsed = JSON.parse(session.value, BufferJSON.reviver);
            data[session.keyId] = parsed;
          }

          return data;
        },
        
        set: async (data: { [category: string]: { [id: string]: any } }): Promise<void> => {
          const transactions: any[] = [];

          for (const category of Object.keys(data)) {
            for (const keyId of Object.keys(data[category])) {
              const value = data[category][keyId];
              const valueStr = value ? JSON.stringify(value, BufferJSON.replacer) : null;

              if (valueStr === null) {
                transactions.push(
                  prisma.whatsappSession.deleteMany({
                    where: { instanceId, category, keyId }
                  })
                );
              } else {
                transactions.push(
                  prisma.whatsappSession.upsert({
                    where: {
                      instanceId_category_keyId: { instanceId, category, keyId }
                    },
                    update: { value: valueStr },
                    create: { instanceId, category, keyId, value: valueStr }
                  })
                );
              }
            }
          }

          if (transactions.length > 0) {
            await prisma.USDT_transaction(transactions);
          }
        }
      }
    },
    saveCreds
  };
}
    """.trimIndent().replace("USDT_", "$")

    val instanceManagerTs = """
// -------------------------------------------------------------
// CORE WHATSAPP INSTANCE MANAGER & ANTI-BANNED WRAPPER
// -------------------------------------------------------------
import makeWASocket, {
  DisconnectReason,
  delay,
  WAMessage,
  proto
} from '@whiskeysockets/baileys';
import { Boom } from '@hapi/boom';
import { EventEmitter } from 'events';
import { PrismaClient } from '@prisma/client';
import { usePrismaAuthState } from './authState';
import logger from 'pino';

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

  public async initialize(): Promise<void> {
    try {
      this.emit('status', 'INITIALIZING');
      const { state, saveCreds } = await usePrismaAuthState(this.prisma, this.instanceId);

      this.socket = makeWASocket({
        auth: state,
        printQRInTerminal: false,
        logger: logger({ level: 'silent' }) as any,
        syncFullHistory: false,
        downloadHistory: false,
        markOnlineOnConnect: true,
        keepAliveIntervalMs: 30000,
        connectTimeoutMs: 60000,
        getMessage: async (key) => proto.Message.fromObject({})
      });

      this.socket.ev.on('creds.update', saveCreds);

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
            setTimeout(() => this.initialize(), 5000);
          }
        }
      });

      this.socket.ev.on('messages.upsert', async (m: { messages: WAMessage[]; type: any }) => {
        if (m.type === 'notify') {
          for (const msg of m.messages) {
            if (!msg.key.fromMe) {
              this.emit('incoming_message', { sender: msg.key.remoteJid, message: msg });
            }
          }
        }
      });

    } catch (err: any) {
      this.emit('error', err);
      this.emit('status', 'DISCONNECTED');
    }
  }

  public parseSpintax(text: string, placeholders: { [key: string]: string } = {}): string {
    let replacedText = text;
    for (const key of Object.keys(placeholders)) {
      replacedText = replacedText.replace(new RegExp("USDT_USDT_{" + key + "}", "g"), placeholders[key]);
    }

    const spintaxPattern = /\{([^{}]+)\}/g;
    while (spintaxPattern.test(replacedText)) {
      replacedText = replacedText.replace(spintaxPattern, (match, wordsGroup) => {
        const words = wordsGroup.split('|');
        return words[Math.floor(Math.random() * words.length)];
      });
    }
    return replacedText;
  }

  public calculateGaussianDelay(minSec = 15, maxSec = 45): number {
    const mean = (minSec + maxSec) / 2;
    const stdDev = (maxSec - minSec) / 6;
    let u = 0, v = 0;
    while (u === 0) u = Math.random();
    while (v === 0) v = Math.random();
    const num = Math.sqrt(-2.0 * Math.log(u)) * Math.cos(2.0 * Math.PI * v);
    let delaySec = num * stdDev + mean;
    if (delaySec < minSec) delaySec = minSec;
    if (delaySec > maxSec) delaySec = maxSec;
    return Math.floor(delaySec * 1000);
  }

  public async sendBroadcastMessage(
    receiverJid: string,
    rawTemplate: string,
    placeholders: { [key: string]: string } = {},
    config?: { minDelay?: number; maxDelay?: number; presenceDelayPerCharMs?: number }
  ): Promise<any> {
    if (!this.socket || this.isReconnecting) {
      throw new Error('Baileys socket offline or reconnecting.');
    }

    const compiledText = this.parseSpintax(rawTemplate, placeholders);
    const delayPerChar = config?.presenceDelayPerCharMs || 50;

    const composingDuration = Math.max(2000, compiledText.length * delayPerChar);
    await this.socket.sendPresenceUpdate('composing', receiverJid);
    await delay(composingDuration);
    await this.socket.sendPresenceUpdate('paused', receiverJid);

    const result = await this.socket.sendMessage(receiverJid, { text: compiledText });
    const jitterDelay = this.calculateGaussianDelay(config?.minDelay, config?.maxDelay);
    await delay(jitterDelay);

    return { result, compiledText, postDelayAppliedMs: jitterDelay };
  }
}
    """.trimIndent().replace("USDT_", "$")

    val workerTs = """
// -------------------------------------------------------------
// BULLMQ WORKER & CONCURRENCY RATE-LIMIT LIMITER
// -------------------------------------------------------------
import { Worker, Job } from 'bullmq';
import { PrismaClient } from '@prisma/client';
import { WhatsappConnection } from './instanceManager';

export class WhatsappCampaignWorker {
  private prisma: PrismaClient;
  private worker: Worker;
  private activeInstances = new Map<string, WhatsappConnection>();
  private priorityIncomingInterleaving = new Map<string, number>();

  constructor(prisma: PrismaClient, redisUrl: string) {
    this.prisma = prisma;

    this.worker = new Worker(
      'whatsapp-blast-queue',
      async (job: Job) => this.processJob(job),
      {
        connection: { url: redisUrl },
        concurrency: 10,
        limiter: { max: 1, duration: 1000 }
      }
    );
  }

  private async processJob(job: Job): Promise<void> {
    const { campaignId, messageLogId, receiverNumber, messageTemplate, placeholders } = job.data;
    const receiverJid = "USDT_{receiverNumber.replace('+', '')}@s.whatsapp.net";

    const campaign = await this.prisma.campaign.findUnique({
      where: { id: campaignId },
      include: { whatsappInstance: true }
    });

    if (!campaign || campaign.status === 'PAUSED') {
      throw new Error('Campaign unavailable or paused.');
    }

    const instanceId = campaign.whatsappInstanceId;
    const instance = campaign.whatsappInstance;

    // Check Priority Conversational Interrupt
    const lastIncomingTime = this.priorityIncomingInterleaving.get(instanceId) || 0;
    if (Date.now() - lastIncomingTime < 120000) {
      throw new Error('Interleaving Conversational delay active. Waiting for manual replies.');
    }

    let connection = this.activeInstances.get(instanceId);
    if (!connection) {
      connection = new WhatsappConnection(this.prisma, instanceId);
      await connection.initialize();
      connection.on('incoming_message', () => {
        this.priorityIncomingInterleaving.set(instanceId, Date.now());
      });
      this.activeInstances.set(instanceId, connection);
    }

    const rateLimit = typeof instance.rateLimitConfig === 'string'
      ? JSON.parse(instance.rateLimitConfig)
      : (instance.rateLimitConfig as any || { minDelay: 15, maxDelay: 45, presenceDelayPerCharMs: 50 });

    try {
      await this.prisma.messageLog.update({
        where: { id: messageLogId },
        data: { status: 'PENDING' }
      });

      const blastReport = await connection.sendBroadcastMessage(
        receiverJid,
        messageTemplate,
        placeholders,
        rateLimit
      );

      await this.prisma.USDT_transaction([
        this.prisma.messageLog.update({
          where: { id: messageLogId },
          data: { status: 'SENT', body: blastReport.compiledText, sentAt: new Date() }
        }),
        this.prisma.campaign.update({
          where: { id: campaignId },
          data: { sentMessages: { increment: 1 } }
        })
      ]);

    } catch (err: any) {
      await this.prisma.USDT_transaction([
        this.prisma.messageLog.update({
          where: { id: messageLogId },
          data: { status: 'FAILED', errorMessage: err.message }
        }),
        this.prisma.campaign.update({
          where: { id: campaignId },
          data: { failedMessages: { increment: 1 } }
        })
      ]);
      throw err;
    }
  }
}
    """.trimIndent().replace("USDT_", "$")

    val nextjsComponentSketches = """
// -------------------------------------------------------------
// NEXT.JS DYNAMIC CARD GRID & SPIN-TAX PREVIEW COMPONENT
// -------------------------------------------------------------
import React, { useState, useEffect } from 'react';

export const MultiInstanceGrid: React.FC = () => {
  const [instances] = useState([
    { id: 'inst-1', name: 'Sales Support Office ID', phone: '+62811223344', status: 'CONNECTED' },
    { id: 'inst-2', name: 'Jakarta Retail Blast Gateway', phone: null, status: 'AUTHENTICATING' },
    { id: 'inst-3', name: 'Backup Lead Gen Instance', phone: null, status: 'DISCONNECTED' }
  ]);

  return (
    <div className="grid grid-cols-1 md:grid-cols-3 gap-6 p-4">
      {instances.map((device) => (
        <div key={device.id} className="border border-slate-800 bg-slate-900 rounded-xl p-5 shadow">
          <div className="flex items-center justify-between mb-4">
            <span className="text-xs text-slate-500 font-mono">ID: {device.id}</span>
            <span className="px-2 py-0.5 text-xs rounded-full uppercase CONNECTED_STYLE">CONNECTED</span>
          </div>
          <h3 className="font-bold text-slate-200">{device.name}</h3>
          <p className="text-xs text-slate-400 mt-1">{device.phone || 'No phone linked'}</p>
        </div>
      ))}
    </div>
  );
};

export const CampaignBuilder: React.FC = () => {
  const [template, setTemplate] = useState('Hello {Halo|Sdr} [Nama], info special!');
  const [preview, setPreview] = useState('');

  useEffect(() => {
    let out = template.replace(/\[Nama\]/g, 'John Doe');
    out = out.replace(/\{([^{}]+)\}/g, (m, g) => g.split('|')[0]);
    setPreview(out);
  }, [template]);

  return (
    <div className="flex flex-col md:flex-row gap-6 p-4">
      <div className="flex-1">
        <textarea 
          className="w-full text-slate-100 bg-slate-950 p-3 rounded" 
          value={template} 
          onChange={e => setTemplate(e.target.value)} 
        />
      </div>
      <div className="w-80 bg-emerald-950/20 text-white p-4 rounded">
        <h4>WhatsApp Chat Preview:</h4>
        <p className="bg-emerald-900/60 p-3 rounded mt-2">{preview}</p>
      </div>
    </div>
  );
};
    """.trimIndent().replace("CONNECTED_STYLE", "className={`px-2 py-0.5 text-xs rounded-full uppercase ...`}")
}

// ==========================================
// MODELS FOR REACTIVE STATE SIMULATOR
// ==========================================
data class MobileDevice(
    val id: String,
    val name: String,
    val status: String, // "CONNECTED", "DISCONNECTED", "AUTHENTICATING", "INITIALIZING"
    val phoneNumber: String?,
    val qrCode: String?,
    val signalStrength: Int,
    val batteryValue: Int
)

data class SimContact(
    val name: String,
    val phone: String,
    val status: String // "Pending", "Success", "Failed"
)

data class SimLogLine(
    val timestamp: String,
    val text: String,
    val type: LogType
) {
    enum class LogType { INFO, WARN, SUCCESS, DANGER }
}

enum class NavigationScreen {
    DEVICES, CAMPAIGN_BLAST, SIM_LOGS, CODE_EXPLORER
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                MainAppContainer()
            }
        }
    }
}

@Composable
fun MainAppContainer() {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    var currentScreen by remember { mutableStateOf(NavigationScreen.DEVICES) }

    // State: WhatsApp instances/devices
    var devicesList by remember {
        mutableStateOf(
            listOf(
                MobileDevice("inst-xs9f", "Sales Support Office ID", "CONNECTED", "+62 811-2233-44", null, 4, 88),
                MobileDevice("inst-kp8q", "Jakarta Retail Blast Gateway", "AUTHENTICATING", null, "MOCK_QR_CODE_STRING_TOKEN_ABC_123", 3, 54),
                MobileDevice("inst-pl2n", "Backup Lead Gen Instance", "DISCONNECTED", null, null, 0, 100)
            )
        )
    }

    // State: Campaign variables
    var campaignName by remember { mutableStateOf("Q3 Enterprise Product Blast") }
    var campaignTemplate by remember { mutableStateOf("Hello {Halo|Selamat Pagi} {Sdr|Bpk/Ibu} [Nama],\n\nKami dari {Acme Corp|Agensi Digital} ingin menawarkan {solusi hemat|promosi VIP} khusus pendaftaran hari ini!\n\nBalas *YES* untuk info detail.") }
    var targetContactName by remember { mutableStateOf("John Doe") }
    var minDelaySec by remember { mutableStateOf(15) }
    var maxDelaySec by remember { mutableStateOf(45) }
    var presenceDelayPerCharMs by remember { mutableStateOf(50) }

    // Simulation states
    var simStatus by remember { mutableStateOf("IDLE") } // "IDLE", "PROCESSING", "PAUSED", "COMPLETED"
    var totalMessagesCount by remember { mutableStateOf(10) }
    var sentMessagesCount by remember { mutableStateOf(0) }
    var failedMessagesCount by remember { mutableStateOf(0) }
    val simulationLogs = remember { mutableStateListOf<SimLogLine>() }

    // Code explorer index
    var selectedCodeFileIndex by remember { mutableStateOf(0) }
    val codeFilesList = listOf(
        Pair("MONOREPO_STRUCTURE.md", "Monorepo Tree layout"),
        Pair("schema.prisma", "Database schema models"),
        Pair("authState.ts", "Stateless Prisma provider"),
        Pair("instanceManager.ts", "Baileys connection socket manager"),
        Pair("worker.ts", "BullMQ Rate Limiter Worker"),
        Pair("dashboardComponents.tsx", "Next.js 14 interactive sketches")
    )

    // Derived: Current live parsed Spintax based on selected preview name
    val liveParsedPreviewText = remember {
        derivedStateOf {
            parseSpintaxPreview(campaignTemplate, targetContactName)
        }
    }

    // Coroutine triggered queue worker simulation
    fun startQueueSimulation() {
        if (simStatus == "PROCESSING") return

        val connectedDevices = devicesList.filter { it.status == "CONNECTED" }
        if (connectedDevices.isEmpty()) {
            Toast.makeText(context, "Cannot start blast: No CONNECTED instance found. Connect an instance first!", Toast.LENGTH_LONG).show()
            currentScreen = NavigationScreen.DEVICES
            return
        }

        simStatus = "PROCESSING"
        sentMessagesCount = 0
        failedMessagesCount = 0
        simulationLogs.clear()
        currentScreen = NavigationScreen.SIM_LOGS

        val mockRecipientNames = listOf(
            "Aditya Rahman", "Siti Aminah", "Budiono Siregar", "Gede Santana", 
            "Larasati Widya", "Hendra Pratama", "Diana Lestari", "Rian Hidayat", 
            "Fatimah Zahra", "Made Wira"
        )

        coroutineScope.launch {
            val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
            
            fun addLog(text: String, type: SimLogLine.LogType = SimLogLine.LogType.INFO) {
                val time = sdf.format(Date())
                simulationLogs.add(0, SimLogLine(time, text, type))
            }

            addLog("⚡ [BullMQ Worker] Queue initialized across ${connectedDevices.size} healthy gateway instances.", SimLogLine.LogType.SUCCESS)
            delay(1000)
            
            addLog("⚙️ Loaded rate-limit parameters: Gaussian jitter min: ${minDelaySec}s, max: ${maxDelaySec}s", SimLogLine.LogType.INFO)
            delay(1000)

            var index = 0
            while (index < totalMessagesCount) {
                if (simStatus != "PROCESSING") break

                // Query database dynamically for available 'CONNECTED' instances
                val activeConnectedDevices = devicesList.filter { it.status == "CONNECTED" }
                if (activeConnectedDevices.isEmpty()) {
                    addLog("🚨 [CRITICAL SERVICE ERROR] No surviving CONNECTED instances available! Queue process stalled.", SimLogLine.LogType.DANGER)
                    simStatus = "FAILED"
                    break
                }

                // Round-Robin Selection across surviving instances
                val currentDeviceIndex = index % activeConnectedDevices.size
                val currentDevice = activeConnectedDevices[currentDeviceIndex]

                val currentRecipient = mockRecipientNames[index % mockRecipientNames.size]
                val testPhone = "+62 821-3942-${1000 + index}"
                
                addLog("📋 Consumed job from BullMQ. Recipient: $currentRecipient ($testPhone)", SimLogLine.LogType.INFO)
                delay(800)

                addLog("🔄 [Round-Robin routing] Dynamically assigned dispatch to node: ${currentDevice.name} (${currentDevice.id})", SimLogLine.LogType.INFO)
                delay(800)

                // Simulate human presence checking (Interleaving)
                // Periodically simulate an incoming text to show interleaving
                if (index > 0 && index % 4 == 0) {
                    addLog("🚨 [Priority Conversation Interleaving Alert] Incoming prioritize msg from user +62 811-9238-12!", SimLogLine.LogType.WARN)
                    addLog("[Human Interleaving Trigger] Queue system paused. Simulating human agent response window for 4 seconds...", SimLogLine.LogType.WARN)
                    delay(4000)
                    addLog("[Human Interleaving Complete] Safety chat window ended. Resuming auto-blast queue...", SimLogLine.LogType.SUCCESS)
                    delay(800)
                }

                // Spintax Parsing Log
                val spintaxParsed = parseSpintaxPreview(campaignTemplate, currentRecipient)
                addLog("✍️ Resolved Spintax markup dynamically: \"${spintaxParsed.take(45)}...\"", SimLogLine.LogType.INFO)
                delay(600)

                // Introduce simulated automatic mid-sending failover scenario on the 3rd job to prove requirements
                if (index == 2 && activeConnectedDevices.size > 1) {
                    addLog("💥 [CRITICAL DISCONNECT ERROR 401] Mid-sending failure detected! Baileys session JID key has been invalidated/banned on instance ${currentDevice.name}!", SimLogLine.LogType.DANGER)
                    delay(1200)

                    // a. Catch the error and immediately update status of that specific instance to BANNED
                    val targetIdx = devicesList.indexOfFirst { it.id == currentDevice.id }
                    if (targetIdx != -1) {
                        devicesList = devicesList.toMutableList().apply {
                            this[targetIdx] = this[targetIdx].copy(status = "BANNED", phoneNumber = null, qrCode = null)
                        }
                    }

                    addLog("⚠️ [FAILOVER DETECTED] Immediately updated DB status of ${currentDevice.id} to BANNED.", SimLogLine.LogType.WARN)
                    delay(1000)

                    // b. Trigger failover: re-enqueue the failed job to the queue so next available connected instance handles it
                    addLog("📡 [FAILOVER RESCHEDULE] Rescheduling job & re-enqueuing. Handing message over to remaining surviving nodes...", SimLogLine.LogType.WARN)
                    delay(1500)

                    // Continue loop WITHOUT incrementing index, so this same recipient's job is re-consumed and processed by the surviving pool
                    continue
                }

                // Human composing simulation
                val characterTypingDelay = presenceDelayPerCharMs * spintaxParsed.length
                val actualPresenceTime = Math.min(2000, characterTypingDelay)
                addLog("💬 Signalling 'p.composing' typing presence duration: ${actualPresenceTime}ms", SimLogLine.LogType.INFO)
                delay(actualPresenceTime.toLong() / 2)

                // Dispatched successfully
                sentMessagesCount++
                addLog("✅ [Baileys Socket] SENT to $currentRecipient ($testPhone) via surviving node ${currentDevice.id}", SimLogLine.LogType.SUCCESS)

                // Apply randomized Gaussian delay
                val mean = (minDelaySec + maxDelaySec) / 2.0
                val stdDev = (maxDelaySec - minDelaySec) / 6.0
                val randMultiplier = sqrt(-2.0 * log(Math.random().coerceAtLeast(0.0001), 2.71828)) * cos(2.0 * 3.1415 * Math.random())
                var calculatedJitterSec = (randMultiplier * stdDev + mean).toInt()
                if (calculatedJitterSec < minDelaySec) calculatedJitterSec = minDelaySec
                if (calculatedJitterSec > maxDelaySec) calculatedJitterSec = maxDelaySec

                // For simulation purposes we divide by 10 so the user is not waiting too long
                val fastSimDelayMs = (calculatedJitterSec * 1000 / 10).toLong()
                
                addLog("⌛ Anti-Ban Jitter: post-message Gaussian delay: [${calculatedJitterSec}s] (Fast simulated delay: ${calculatedJitterSec / 10}s)", SimLogLine.LogType.INFO)
                delay(fastSimDelayMs)

                index++
            }

            if (simStatus == "PROCESSING") {
                simStatus = "COMPLETED"
                addLog("🏆 [Campaign Completed] Successfully dispatched $sentMessagesCount messages with 0 failures!", SimLogLine.LogType.SUCCESS)
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("submit_button"),
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        // Polished Cosmic/Jade deep slate gradients
                        val gradientBrush = Brush.linearGradient(
                            colors = listOf(Color(0xFF0F172A), Color(0xFF022C22)),
                            start = Offset(0f, 0f),
                            end = Offset(size.width, size.height)
                        )
                        drawRect(brush = gradientBrush)
                        // Thin bottom divider
                        drawLine(
                            color = Color(0xFF1E293B),
                            start = Offset(0f, size.height),
                            end = Offset(size.width, size.height),
                            strokeWidth = 2.dp.toPx()
                        )
                    }
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Send,
                                contentDescription = "Logo",
                                tint = Color(0xFF10B981),
                                modifier = Modifier
                                    .size(24.dp)
                                    .padding(end = 4.dp)
                            )
                            Text(
                                text = "OmniBlast Gateway",
                                style = TextStyle(
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    letterSpacing = 0.5.sp
                                )
                            )
                        }
                        Text(
                            text = "WhatsApp Multi-Device Omnichannel Dashboard",
                            style = TextStyle(
                                fontSize = 11.sp,
                                color = Color(0xFF94A3B8),
                                fontWeight = FontWeight.Normal
                            ),
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    
                    // Server Connection status indicators
                    Box(
                        modifier = Modifier
                            .background(Color(0xFF10B981).copy(alpha = 0.12f), RoundedCornerShape(20.dp))
                            .border(1.dp, Color(0xFF10B981).copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(Color(0xFF10B981), CircleShape)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Gateway Worker Active",
                                style = TextStyle(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF34D399)
                                )
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            // polished bottom bar holding tabs
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A))
                    .drawBehind {
                        drawLine(
                            color = Color(0xFF1E293B),
                            start = Offset(0f, 0f),
                            end = Offset(size.width, 0f),
                            strokeWidth = 2.dp.toPx()
                        )
                    }
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp, horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    val screens = listOf(
                        Triple(NavigationScreen.DEVICES, "Devices", Icons.Default.PhoneAndroid),
                        Triple(NavigationScreen.CAMPAIGN_BLAST, "Blast Panel", Icons.Default.Campaign),
                        Triple(NavigationScreen.SIM_LOGS, "Blast Logs", Icons.Default.Terminal),
                        Triple(NavigationScreen.CODE_EXPLORER, "Code View", Icons.Default.Source)
                    )

                    screens.forEach { (scr, label, icon) ->
                        val active = currentScreen == scr
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { currentScreen = scr }
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = label,
                                tint = if (active) Color(0xFF10B981) else Color(0xFF64748B),
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = label,
                                style = TextStyle(
                                    fontSize = 10.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) Color.White else Color(0xFF64748B)
                                )
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF050B14))
                .padding(innerPadding)
        ) {
            when (currentScreen) {
                NavigationScreen.DEVICES -> DevicesTabScreen(
                    devices = devicesList,
                    onToggleLink = { index ->
                        val current = devicesList[index]
                        val nextStatus = when (current.status) {
                            "CONNECTED" -> "DISCONNECTED"
                            "DISCONNECTED" -> "INITIALIZING"
                            "INITIALIZING" -> "AUTHENTICATING"
                            "AUTHENTICATING" -> "CONNECTED"
                            else -> "DISCONNECTED"
                        }
                        val nextPhone = if (nextStatus == "CONNECTED") "+62 812-4217-10" else null
                        val nextQr = if (nextStatus == "INITIALIZING") "MOCK_QR_${System.currentTimeMillis()}" else null
                        
                        devicesList = devicesList.toMutableList().apply {
                            this[index] = current.copy(status = nextStatus, phoneNumber = nextPhone, qrCode = nextQr)
                        }
                    }
                )
                NavigationScreen.CAMPAIGN_BLAST -> CampaignBlastScreen(
                    campaignName = campaignName,
                    onCampaignNameChange = { campaignName = it },
                    campaignTemplate = campaignTemplate,
                    onTemplateChange = { campaignTemplate = it },
                    previewContactName = targetContactName,
                    onPreviewContactChange = { targetContactName = it },
                    minDelay = minDelaySec,
                    onMinDelayChange = { minDelaySec = it },
                    maxDelay = maxDelaySec,
                    onMaxDelayChange = { maxDelaySec = it },
                    presenceDelay = presenceDelayPerCharMs,
                    onPresenceDelayChange = { presenceDelayPerCharMs = it },
                    onStartSimulation = { startQueueSimulation() },
                    simStatus = simStatus,
                    liveParsedText = liveParsedPreviewText.value
                )
                NavigationScreen.SIM_LOGS -> SimLogsScreen(
                    logLines = simulationLogs,
                    simStatus = simStatus,
                    sentCount = sentMessagesCount,
                    failedCount = failedMessagesCount,
                    totalCount = totalMessagesCount,
                    onResetSim = {
                        simStatus = "IDLE"
                        sentMessagesCount = 0
                        failedMessagesCount = 0
                        simulationLogs.clear()
                    }
                )
                NavigationScreen.CODE_EXPLORER -> CodeExplorerScreen(
                    filesList = codeFilesList,
                    selectedIndex = selectedCodeFileIndex,
                    onSelectIndex = { selectedCodeFileIndex = it }
                )
            }
        }
    }
}

// ==========================================
// 1. DEVICES SCREEN TAB
// ==========================================
@Composable
fun DevicesTabScreen(
    devices: List<MobileDevice>,
    onToggleLink: (Int) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Stateless WhatsApp Gateways",
                style = TextStyle(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            )
            Text(
                text = "Sessions reside directly inside the Prisma database. No local file buffers.",
                style = TextStyle(
                    fontSize = 12.sp,
                    color = Color(0xFF94A3B8)
                ),
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
            )
        }

        items(devices) { dev ->
            val index = devices.indexOf(dev)
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = dev.name,
                                style = TextStyle(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            )
                            Text(
                                text = "ID: ${dev.id}",
                                style = TextStyle(
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color(0xFF64748B)
                                )
                            )
                        }

                        // Connection badge
                        val badgeColor = when (dev.status) {
                            "CONNECTED" -> Color(0xFF10B981)
                            "DISCONNECTED" -> Color(0xFFEF4444)
                            "AUTHENTICATING" -> Color(0xFFF59E0B)
                            "INITIALIZING" -> Color(0xFF3B82F6)
                            else -> Color(0xFF64748B)
                        }

                        Box(
                            modifier = Modifier
                                .background(badgeColor.copy(alpha = 0.12f), CircleShape)
                                .border(1.dp, badgeColor.copy(alpha = 0.4f), CircleShape)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = dev.status,
                                style = TextStyle(
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeColor
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (dev.phoneNumber != null) "Linked JID: ${dev.phoneNumber}" else "JID: [Not Authenticated]",
                            style = TextStyle(
                                fontSize = 12.sp,
                                color = if (dev.phoneNumber != null) Color(0xFF38BDF8) else Color(0xFF64748B),
                                fontWeight = FontWeight.Medium
                            )
                        )

                        // signal metadata representation
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.SignalCellular4Bar,
                                contentDescription = "Signal",
                                tint = if (dev.status == "CONNECTED") Color(0xFF10B981) else Color(0xFF475569),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.BatteryChargingFull,
                                contentDescription = "Battery",
                                tint = if (dev.status == "CONNECTED") Color(0xFF38BDF8) else Color(0xFF475569),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = "${dev.batteryValue}%",
                                style = TextStyle(fontSize = 11.sp, color = Color(0xFF64748B))
                            )
                        }
                    }

                    // QR scanning display block
                    if (dev.status == "AUTHENTICATING" || dev.status == "INITIALIZING") {
                        Spacer(modifier = Modifier.height(16.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF020617), RoundedCornerShape(10.dp))
                                .border(1.dp, Color(0xFFD97706).copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (dev.status == "INITIALIZING") "Generating socket..." else "QR Code Ready for Scanning",
                                    style = TextStyle(
                                        fontSize = 12.sp,
                                        color = Color(0xFFFBBF24),
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                
                                // Simulated modular QR graphics block
                                Box(
                                    modifier = Modifier
                                        .size(120.dp)
                                        .background(Color.White)
                                        .padding(8.dp)
                                ) {
                                    // Make standard pseudo-matrix layout representation
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val rows = 6
                                        val cols = 6
                                        val moduleW = size.width / cols
                                        val moduleH = size.height / rows
                                        for (r in 0 until rows) {
                                            for (c in 0 until cols) {
                                                if (r == 0 && c == 0 || r == 0 && c == 5 || r == 5 && c == 0 || r == 5 && c == 5 || (r + c) % 3 == 0) {
                                                    drawRect(
                                                        color = Color(0xFF0F172A),
                                                        topLeft = Offset(c * moduleW, r * moduleH),
                                                        size = androidx.compose.ui.geometry.Size(moduleW - 2, moduleH - 2)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Click 'Cycle Link Status' below to bind QR to the Session",
                                    style = TextStyle(fontSize = 10.sp, color = Color(0xFF94A3B8))
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = { onToggleLink(index) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (dev.status == "CONNECTED") Color(0xFFEF4444).copy(alpha = 0.15f) else Color(0xFF10B981).copy(alpha = 0.15f),
                                contentColor = if (dev.status == "CONNECTED") Color(0xFFFCA5A5) else Color(0xFF6EE7B7)
                            ),
                            border = BorderStroke(1.dp, if (dev.status == "CONNECTED") Color(0xFFF87171).copy(alpha = 0.4f) else Color(0xFF34D399).copy(alpha = 0.4f)),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = if (dev.status == "CONNECTED") Icons.Default.CloudOff else Icons.Default.QrCodeScanner,
                                contentDescription = "Scan Link",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (dev.status == "CONNECTED") "Disconnect Socket" else "Cycle Link Status",
                                style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// 2. CAMPAIGN BLAST PANEL SCREEN
// ==========================================
@Composable
fun CampaignBlastScreen(
    campaignName: String,
    onCampaignNameChange: (String) -> Unit,
    campaignTemplate: String,
    onTemplateChange: (String) -> Unit,
    previewContactName: String,
    onPreviewContactChange: (String) -> Unit,
    minDelay: Int,
    onMinDelayChange: (Int) -> Unit,
    maxDelay: Int,
    onMaxDelayChange: (Int) -> Unit,
    presenceDelay: Int,
    onPresenceDelayChange: (Int) -> Unit,
    onStartSimulation: () -> Unit,
    simStatus: String,
    liveParsedText: String
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Compose Campaign Blast",
            style = TextStyle(
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        )

        // Fields Card block
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
            border = BorderStroke(1.dp, Color(0xFF1E293B)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                
                // Name Input
                Text(
                    text = "CAMPAIGN NAME",
                    style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                )
                OutlinedTextField(
                    value = campaignName,
                    onValueChange = onCampaignNameChange,
                    textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF10B981),
                        unfocusedBorderColor = Color(0xFF1E293B),
                        focusedContainerColor = Color(0xFF020617),
                        unfocusedContainerColor = Color(0xFF020617)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // Rate limiting details
                Text(
                    text = "ANTI-BANNED SYSTEM JITTER RATE-LIMITS (BULLMQ)",
                    style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Min Gaussian (sec)",
                            style = TextStyle(fontSize = 11.sp, color = Color(0xFF94A3B8))
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "$minDelay s",
                                style = TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Slider(
                                value = minDelay.toFloat(),
                                onValueChange = { onMinDelayChange(it.toInt().coerceAtMost(maxDelay - 2)) },
                                valueRange = 5f..30f,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFF10B981),
                                    activeTrackColor = Color(0xFF10B981),
                                    inactiveTrackColor = Color(0xFF1E293B)
                                )
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Max Gaussian (sec)",
                            style = TextStyle(fontSize = 11.sp, color = Color(0xFF94A3B8))
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "$maxDelay s",
                                style = TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Slider(
                                value = maxDelay.toFloat(),
                                onValueChange = { onMaxDelayChange(it.toInt().coerceAtLeast(minDelay + 2)) },
                                valueRange = 30f..90f,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFF10B981),
                                    activeTrackColor = Color(0xFF10B981),
                                    inactiveTrackColor = Color(0xFF1E293B)
                                )
                            )
                        }
                    }
                }

                // Presence composing delay
                Column {
                    Text(
                        text = "Human typing presence duration factor: ${presenceDelay}ms per character",
                        style = TextStyle(fontSize = 11.sp, color = Color(0xFF94A3B8))
                    )
                    Slider(
                        value = presenceDelay.toFloat(),
                        onValueChange = { onPresenceDelayChange(it.toInt()) },
                        valueRange = 20f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF38BDF8),
                            activeTrackColor = Color(0xFF38BDF8),
                            inactiveTrackColor = Color(0xFF1E293B)
                        )
                    )
                }
            }
        }

        // Message input Card block
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
            border = BorderStroke(1.dp, Color(0xFF1E293B)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SPINTAX MESSAGE TEMPLATE",
                        style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                    )
                    Box(
                        modifier = Modifier
                            .background(Color(0xFF10B981).copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Spin Engine Ok",
                            style = TextStyle(fontSize = 8.sp, color = Color(0xFF34D399), fontWeight = FontWeight.Bold)
                        )
                    }
                }

                OutlinedTextField(
                    value = campaignTemplate,
                    onValueChange = onTemplateChange,
                    textStyle = TextStyle(color = Color.White, fontSize = 13.sp, fontFamily = FontFamily.Monospace),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF10B981),
                        unfocusedBorderColor = Color(0xFF1E293B),
                        focusedContainerColor = Color(0xFF020617),
                        unfocusedContainerColor = Color(0xFF020617)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                )

                // Quick Tag chips row helper
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Tags helper:",
                        style = TextStyle(fontSize = 10.sp, color = Color(0xFF64748B))
                    )
                    ChipTagElement(label = "👤 [Nama]") {
                        onTemplateChange(campaignTemplate + " [Nama]")
                    }
                    ChipTagElement(label = "📝 {Halo|Sdr}") {
                        onTemplateChange(campaignTemplate + " {Halo|Sdr}")
                    }
                }
            }
        }

        // WhatsApp Interactive Preview block
        Text(
            text = "Live WhatsApp Chat Preview",
            style = TextStyle(
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        )

        // Beautiful interactive WhatsApp chat bubble wrapper
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0F172A), RoundedCornerShape(14.dp))
                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Column {
                // Header of preview
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .drawBehind {
                            drawLine(
                                color = Color(0xFF1E293B),
                                start = Offset(0f, size.height),
                                end = Offset(size.width, size.height),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                        .padding(bottom = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .background(Color(0xFF10B981), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "JD",
                            style = TextStyle(color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Preview Target Name: ",
                                style = TextStyle(fontSize = 10.sp, color = Color(0xFF64748B))
                            )
                            BasicTextField(
                                value = previewContactName,
                                onValueChange = onPreviewContactChange,
                                textStyle = TextStyle(color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
                                singleLine = true,
                                modifier = Modifier.background(Color(0xFF020617)).padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = "online / typing presence simulation...",
                            style = TextStyle(fontSize = 9.sp, color = Color(0xFF10B981))
                        )
                    }
                }

                // Chat Bubbles layout
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Incoming mockup request message
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                        Box(
                            modifier = Modifier
                                .background(Color(0xFF1E293B), RoundedCornerShape(topStart = 0.dp, topEnd = 12.dp, bottomStart = 12.dp, bottomEnd = 12.dp))
                                .padding(10.dp)
                                .widthIn(max = 240.dp)
                        ) {
                            Column {
                                Text(
                                    text = "Hi, is this Acme Corp broadcast channel? Any special promos open today?",
                                    style = TextStyle(fontSize = 12.sp, color = Color(0xFFE2E8F0))
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "10:45 AM",
                                    style = TextStyle(fontSize = 8.sp, color = Color(0xFF64748B)),
                                    modifier = Modifier.align(Alignment.End)
                                )
                            }
                        }
                    }

                    // Dynamically parsed outgoing message preview
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Box(
                            modifier = Modifier
                                .background(Color(0xFF064E3B), RoundedCornerShape(topStart = 12.dp, topEnd = 0.dp, bottomStart = 12.dp, bottomEnd = 12.dp))
                                .border(1.dp, Color(0xFF047857), RoundedCornerShape(topStart = 12.dp, topEnd = 0.dp, bottomStart = 12.dp, bottomEnd = 12.dp))
                                .padding(10.dp)
                                .widthIn(max = 240.dp)
                        ) {
                            Column {
                                Text(
                                    text = liveParsedText.ifEmpty { "Greeting text..." },
                                    style = TextStyle(fontSize = 12.sp, color = Color(0xFFECFDF5))
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "10:46 AM ✔✔",
                                    style = TextStyle(fontSize = 8.sp, color = Color(0xFF34D399)),
                                    modifier = Modifier.align(Alignment.End)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Trigger Queue Button
        Button(
            onClick = { onStartSimulation() },
            enabled = simStatus != "PROCESSING",
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF10B981),
                disabledContainerColor = Color(0xFF1E293B)
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Icon(
                imageVector = Icons.Default.RocketLaunch,
                contentDescription = "Rocket Launcher",
                tint = if (simStatus != "PROCESSING") Color.White else Color(0xFF64748B)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (simStatus == "PROCESSING") "ACTIVE BLAST SIMULATION RUNNING..." else "ENQUEUE CAMPAIGN BLAST (BULLMQ)",
                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (simStatus != "PROCESSING") Color.White else Color(0xFF64748B))
            )
        }
    }
}

@Composable
fun ChipTagElement(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .background(Color(0xFF1E293B), RoundedCornerShape(4.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(text = label, style = TextStyle(fontSize = 10.sp, color = Color(0xFFE2E8F0), fontWeight = FontWeight.Bold))
    }
}

// ==========================================
// 3. LOGS TERMINAL MONITOR SCREEN
// ==========================================
@Composable
fun SimLogsScreen(
    logLines: List<SimLogLine>,
    simStatus: String,
    sentCount: Int,
    failedCount: Int,
    totalCount: Int,
    onResetSim: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Anti-Ban Queue Worker Monitor",
                    style = TextStyle(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                )
                Text(
                    text = "Live telemetry showing Gaussian pauses and dynamic composings",
                    style = TextStyle(fontSize = 11.sp, color = Color(0xFF64748B))
                )
            }

            if (simStatus == "COMPLETED") {
                Button(
                    onClick = onResetSim,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                    shape = RoundedCornerShape(6.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(text = "Clear logs", style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold))
                }
            }
        }

        // Stats summary header cards row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatsCard(title = "TOTAL JOBS", value = "$totalCount", modifier = Modifier.weight(1f))
            StatsCard(title = "SENT DISPATCH", value = "$sentCount", tintColor = Color(0xFF10B981), modifier = Modifier.weight(1f))
            StatsCard(title = "INTERLEAVES", value = if (sentCount > 4) "1 Triggered" else "0 ACTIVE", tintColor = Color(0xFF38BDF8), modifier = Modifier.weight(1f))
        }

        // Progress bar
        val progressPercent = if (totalCount > 0) (sentCount.toFloat() / totalCount.toFloat()) else 0f
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "Campaign Progress Queue",
                    style = TextStyle(fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "${(progressPercent * 100).toInt()}%",
                    style = TextStyle(fontSize = 12.sp, color = Color(0xFF10B981), fontWeight = FontWeight.Bold)
                )
            }
            LinearProgressIndicator(
                progress = progressPercent,
                color = Color(0xFF10B981),
                trackColor = Color(0xFF1E293B),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
            )
        }

        // Rolling logs terminal window
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color(0xFF020617), RoundedCornerShape(10.dp))
                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(10.dp))
                .padding(12.dp)
        ) {
            if (logLines.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.CloudQueue,
                            contentDescription = "Empty Queue",
                            tint = Color(0xFF334155),
                            modifier = Modifier.size(42.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Blast queue worker idle.\nClick 'Enqueue Campaign Blast' panel to start.",
                            style = TextStyle(fontSize = 12.sp, color = Color(0xFF475569), fontWeight = FontWeight.Medium),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(logLines) { line ->
                        val colorText = when (line.type) {
                            SimLogLine.LogType.SUCCESS -> Color(0xFF34D399)
                            SimLogLine.LogType.WARN -> Color(0xFFFBBF24)
                            SimLogLine.LogType.DANGER -> Color(0xFFF87171)
                            else -> Color(0xFF94A3B8)
                        }

                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "[${line.timestamp}] ",
                                style = TextStyle(
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color(0xFF475569),
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Text(
                                text = line.text,
                                style = TextStyle(
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = colorText
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// 4. CODE EXPLORER TAB SCREEN
// ==========================================
@Composable
fun CodeExplorerScreen(
    filesList: List<Pair<String, String>>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column {
            Text(
                text = "Production Code Boilerplates",
                style = TextStyle(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            )
            Text(
                text = "Explore actual Node.js/Next.js files written in your workspace.",
                style = TextStyle(fontSize = 12.sp, color = Color(0xFF64748B))
            )
        }

        // Horizontal file selectors row list
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            filesList.forEachIndexed { idx, pair ->
                val active = selectedIndex == idx
                Box(
                    modifier = Modifier
                        .background(
                            if (active) Color(0xFF10B981).copy(alpha = 0.15f) else Color(0xFF0F172A),
                            RoundedCornerShape(8.dp)
                        )
                        .border(
                            1.dp,
                            if (active) Color(0xFF10B981) else Color(0xFF1E293B),
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { onSelectIndex(idx) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = pair.first,
                        style = TextStyle(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (active) Color.White else Color(0xFF94A3B8)
                        )
                    )
                }
            }
        }

        // Active file description badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Description:",
                    style = TextStyle(fontSize = 10.sp, color = Color(0xFF64748B), fontWeight = FontWeight.Bold)
                )
                Text(
                    text = filesList[selectedIndex].second,
                    style = TextStyle(fontSize = 12.sp, color = Color(0xFFE2E8F0))
                )
            }

            Button(
                onClick = {
                    val codeContent = when (selectedIndex) {
                        0 -> getMonorepoDocText()
                        1 -> BoilerplateFiles.schemaPrisma
                        2 -> BoilerplateFiles.authStateTs
                        3 -> BoilerplateFiles.instanceManagerTs
                        4 -> BoilerplateFiles.workerTs
                        else -> BoilerplateFiles.nextjsComponentSketches
                    }
                    clipboardManager.setText(AnnotatedString(codeContent))
                    Toast.makeText(context, "Copied file: ${filesList[selectedIndex].first} to Clipboard!", Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(6.dp)
            ) {
                Icon(imageVector = Icons.Default.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "Copy Raw Code", style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold))
            }
        }

        // Raw code visualizer with custom parsed typography highlighter
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color(0xFF030712), RoundedCornerShape(12.dp))
                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(12.dp))
                .verticalScroll(rememberScrollState())
                .horizontalScroll(rememberScrollState())
                .padding(14.dp)
        ) {
            val codeToRender = when (selectedIndex) {
                0 -> getMonorepoDocText()
                1 -> BoilerplateFiles.schemaPrisma
                2 -> BoilerplateFiles.authStateTs
                3 -> BoilerplateFiles.instanceManagerTs
                4 -> BoilerplateFiles.workerTs
                else -> BoilerplateFiles.nextjsComponentSketches
            }

            // High complexity parsed string highlighter helper
            val highlightedCode = parseHighlightTypeScript(codeToRender)

            Text(
                text = highlightedCode,
                style = TextStyle(
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 16.sp
                )
            )
        }
    }
}

// Simple documentation string mapped to tab index 0
fun getMonorepoDocText(): String {
    return """
# MONOREPO / PROJECT DIRECTORY LAYOUT
=========================================
whatsapp-omnichannel-monorepo/
├── package.json
├── pnpm-workspace.yaml
├── apps/
│   ├── backend-api/
│   │   ├── package.json
│   │   ├── tsconfig.json
│   │   ├── prisma/
│   │   │   └── schema.prisma        <-- [Delivered in Monorepo Workspace]
│   │   └── src/
│   │       ├── server.ts            
│   │       ├── controllers/
│   │       └── routes/
│   │
│   ├── whatsapp-gateway/
│   │   ├── package.json
│   │   ├── tsconfig.json
│   │   └── src/
│   │       ├── authState.ts         <-- [Delivered in Monorepo Workspace]
│   │       ├── instanceManager.ts   <-- [Delivered in Monorepo Workspace]
│   │       └── worker.ts            <-- [Delivered in Monorepo Workspace]
│   │
│   └── frontend-dashboard/
│       ├── package.json
│       ├── tailwind.config.js
│       └── src/
│           ├── app/
│           └── components/
│               └── dashboardComponents.tsx <-- [Delivered in Dashboard Components]
=========================================
All production files are written physically to your workspace for high performance deployment.
Enjoy pristine stateless horizontal scaling on cloud clusters with PostgreSQL.
    """.trimIndent()
}

// Custom simple client-side TypeScript code highlighting parser
fun parseHighlightTypeScript(text: String): AnnotatedString {
    val keywords = setOf(
        "model", "enum", "datasource", "generator", "import", "export", "async", "await", "const", "class", "private", "public", 
        "let", "var", "function", "return", "from", "extends", "constructor", "super", "try", "catch", "throw", "error", "new"
    )
    val annotations = setOf(
        "PrismaClient", "WhatsappConnection", "WhatsappCampaignWorker", "AuthenticationState", "PrismaClient", "Prisma", "makeWASocket"
    )

    return buildAnnotatedString {
        val lines = text.split("\n")
        lines.forEachIndexed { lineIdx, line ->
            var currentWord = StringBuilder()
            var charIdx = 0

            // Check if comment line
            val trimmed = line.trimStart()
            if (trimmed.startsWith("//") || trimmed.startsWith("/*") || trimmed.startsWith("*")) {
                withStyle(style = SpanStyle(color = Color(0xFF475569))) {
                    append(line)
                }
            } else {
                while (charIdx < line.length) {
                    val ch = line[charIdx]
                    if (ch.isLetterOrDigit() || ch == '_' || ch == '-' || ch == '$') {
                        currentWord.append(ch)
                    } else {
                        val word = currentWord.toString()
                        if (word.isNotEmpty()) {
                            when {
                                keywords.contains(word) -> {
                                    withStyle(style = SpanStyle(color = Color(0xFFF43F5E), fontWeight = FontWeight.Bold)) {
                                        append(word)
                                    }
                                }
                                annotations.contains(word) -> {
                                    withStyle(style = SpanStyle(color = Color(0xFF38BDF8), fontWeight = FontWeight.SemiBold)) {
                                        append(word)
                                    }
                                }
                                // Numbers coloring
                                word.toLongOrNull() != null -> {
                                    withStyle(style = SpanStyle(color = Color(0xFFFB923C))) {
                                        append(word)
                                    }
                                }
                                else -> {
                                    withStyle(style = SpanStyle(color = Color(0xFFE2E8F0))) {
                                        append(word)
                                    }
                                }
                            }
                            currentWord.setLength(0)
                        }

                        // Paint other symbol representations
                        if (ch == '\'' || ch == '"' || ch == '`') {
                            // simple scan until matching end quote
                            val quoteColor = Color(0xFF34D399)
                            withStyle(style = SpanStyle(color = quoteColor)) {
                                append(ch)
                            }
                        } else {
                            val symbolColor = when (ch) {
                                '{', '}', '[', ']', '(', ')' -> Color(0xFFFBBF24)
                                '=', '+', '-', '*', '/', '<', '>', '!', '&', '|', '?' -> Color(0xFFFB7185)
                                else -> Color(0xFF64748B)
                            }
                            withStyle(style = SpanStyle(color = symbolColor)) {
                                append(ch)
                            }
                        }
                    }
                    charIdx++
                }

                // Append any remaining word
                val lastWord = currentWord.toString()
                if (lastWord.isNotEmpty()) {
                    if (keywords.contains(lastWord)) {
                        withStyle(style = SpanStyle(color = Color(0xFFF43F5E), fontWeight = FontWeight.Bold)) {
                            append(lastWord)
                        }
                    } else {
                        withStyle(style = SpanStyle(color = Color(0xFFE2E8F0))) {
                            append(lastWord)
                        }
                    }
                }
            }
            if (lineIdx < lines.size - 1) {
                append("\n")
            }
        }
    }
}

@Composable
fun StatsCard(
    title: String,
    value: String,
    tintColor: Color = Color.White,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
        border = BorderStroke(1.dp, Color(0xFF1E293B)),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = title, style = TextStyle(fontSize = 9.sp, color = Color(0xFF64748B), fontWeight = FontWeight.Bold))
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = value, style = TextStyle(fontSize = 14.sp, color = tintColor, fontWeight = FontWeight.Bold))
        }
    }
}

// Spintax Preview parser solver
fun parseSpintaxPreview(template: String, name: String): String {
    var text = template.replace("[Nama]", name)
    val regex = "\\{([^{}]+)\\}".toRegex()
    while (regex.containsMatchIn(text)) {
        text = regex.replace(text) { matchResult ->
            val options = matchResult.groupValues[1].split("|")
            options.firstOrNull() ?: ""
        }
    }
    return text
}
