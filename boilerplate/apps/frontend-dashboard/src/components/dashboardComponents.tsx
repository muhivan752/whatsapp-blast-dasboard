import React, { useState, useEffect } from 'react';

// ==========================================
// TYPE DEFINITIONS OR TYPES
// ==========================================
export interface WhatsappInstance {
  id: string;
  name: string;
  phone: string | null;
  status: 'CONNECTED' | 'DISCONNECTED' | 'AUTHENTICATING' | 'INITIALIZING';
  qrCode: string | null;
  speedConfig: {
    minDelay: number;
    maxDelay: number;
  };
}

export interface Campaign {
  name: string;
  template: string;
  targetGroup: string;
  placeholderName: string;
}

// ==========================================
// 1. WHATSAPP MULTI-INSTANCE CARD GRID
// ==========================================
export const MultiInstanceGrid: React.FC = () => {
  const [instances, setInstances] = useState<WhatsappInstance[]>([
    {
      id: 'inst-1',
      name: 'Sales Support Office ID',
      phone: '+62811223344',
      status: 'CONNECTED',
      qrCode: null,
      speedConfig: { minDelay: 15, maxDelay: 45 }
    },
    {
      id: 'inst-2',
      name: 'Jakarta Retail Blast Gateway',
      phone: null,
      status: 'AUTHENTICATING',
      qrCode: '0001_mock_baileys_qr_code_stream_data_hash_xyz_token',
      speedConfig: { minDelay: 20, maxDelay: 50 }
    },
    {
      id: 'inst-3',
      name: 'Backup Lead Gen Instance',
      phone: null,
      status: 'DISCONNECTED',
      qrCode: null,
      speedConfig: { minDelay: 15, maxDelay: 45 }
    }
  ]);

  const handleReconnect = (instanceId: string) => {
    setInstances(prev =>
      prev.map(inst =>
        inst.id === instanceId
          ? { ...inst, status: 'INITIALIZING', qrCode: '0002_rebuilt_qr_connection_hash_token_abc' }
          : inst
      )
    );
  };

  const handleDisconnect = (instanceId: string) => {
    setInstances(prev =>
      prev.map(inst =>
        inst.id === instanceId
          ? { ...inst, status: 'DISCONNECTED', phone: null, qrCode: null }
          : inst
      )
    );
  };

  return (
    <div className="w-full space-y-6">
      <div className="flex flex-col md:flex-row justify-between items-start md:items-center gap-4">
        <div>
          <h2 className="text-xl font-bold text-slate-100 tracking-tight">Active Gateway Instances</h2>
          <p className="text-sm text-slate-400">Manage stateless whiskey/baileys session sockets paired with PostgreSQL.</p>
        </div>
        <button className="px-4 py-2 bg-indigo-600 hover:bg-indigo-500 rounded-lg text-sm text-slate-100 font-medium transition duration-200 shadow-md">
          + Add New Device
        </button>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6">
        {instances.map((device) => (
          <div 
            key={device.id} 
            className="flex flex-col rounded-xl border border-slate-800 bg-slate-900/60 backdrop-blur-md p-5 shadow-lg relative overflow-hidden group"
          >
            {/* Status Pulse Bar */}
            <div className="flex items-center justify-between mb-4">
              <span className="text-xs font-semibold text-slate-500 tracking-wider">ID: {device.id}</span>
              <div className="flex items-center gap-1.5 px-3 py-1 bg-slate-950/40 rounded-full border border-slate-800">
                <span className={`w-2 h-2 rounded-full ${
                  device.status === 'CONNECTED' ? 'bg-emerald-500 animate-pulse' :
                  device.status === 'AUTHENTICATING' ? 'bg-amber-500 animate-bounce' :
                  'bg-rose-500'
                }`} />
                <span className="text-[10px] font-bold text-slate-300 uppercase tracking-wide">{device.status}</span>
              </div>
            </div>

            {/* Title & Phone Info */}
            <h3 className="text-md font-bold text-slate-200 mt-1">{device.name}</h3>
            <p className="text-xs text-slate-400 mt-1 flex items-center gap-1">
              {device.phone ? (
                <span>Connected: <strong className="text-indigo-400 font-mono">{device.phone}</strong></span>
              ) : (
                <span className="italic">No linked target account dial.</span>
              )}
            </p>

            {/* Speed Jitter stats info */}
            <div className="mt-4 p-3 bg-slate-950/30 rounded-lg border border-slate-800/60 flex justify-between text-xs text-slate-400">
              <div>
                <span className="block text-[10px] text-slate-500 font-semibold uppercase">Min Delay</span>
                <span className="font-mono text-slate-300 font-medium">{device.speedConfig.minDelay} seconds</span>
              </div>
              <div className="text-right">
                <span className="block text-[10px] text-slate-500 font-semibold uppercase">Max Delay</span>
                <span className="font-mono text-slate-300 font-medium">{device.speedConfig.maxDelay} seconds</span>
              </div>
            </div>

            {/* QR Scanner Overlay Area */}
            {device.status === 'AUTHENTICATING' && device.qrCode && (
              <div className="mt-5 p-4 rounded-lg bg-slate-950/80 border border-amber-500/30 flex flex-col items-center">
                <div className="relative w-36 h-36 bg-white p-2 rounded flex items-center justify-center">
                  {/* Styled Mock QR Code Matrix blocks */}
                  <div className="w-full h-full border-4 border-slate-900 grid grid-cols-6 gap-0.5 opacity-90">
                    {Array.from({ length: 36 }).map((_, i) => (
                      <div key={i} className={`rounded-sm ${(i % 3 === 0 || i % 7 === 0 || i < 6 || i > 30) ? 'bg-slate-950' : 'bg-transparent'}`} />
                    ))}
                  </div>
                  <div className="absolute inset-x-0 top-1/2 h-0.5 bg-indigo-500 animate-pulse" />
                </div>
                <span className="text-[10px] text-amber-400 font-medium mt-3 text-center animate-pulse">
                  Scan via WhatsApp Linked Devices
                </span>
              </div>
            )}

            {/* Interactive Action Controls */}
            <div className="mt-5 flex gap-2 pt-4 border-t border-slate-800/80 mt-auto">
              {device.status === 'CONNECTED' ? (
                <button 
                  onClick={() => handleDisconnect(device.id)}
                  className="w-full py-1.5 bg-rose-500/10 hover:bg-rose-500/25 border border-rose-500/30 text-rose-300 rounded text-xs font-semibold tracking-wide transition duration-150"
                >
                  Unlink Device
                </button>
              ) : (
                <button 
                  onClick={() => handleReconnect(device.id)}
                  className="w-full py-1.5 bg-indigo-500/10 hover:bg-indigo-500/25 border border-indigo-500/30 text-indigo-300 rounded text-xs font-semibold tracking-wide transition duration-150"
                >
                  Generate New QR
                </button>
              )}
            </div>
          </div>
        ))}
      </div>
    </div>
  );
};

// ==========================================
// 2. HARDENED CAMPAIGN BUILDER & ACTIVE CHAT PREVIEW
// ==========================================
export const CampaignBuilder: React.FC = () => {
  const [campaign, setCampaign] = useState<Campaign>({
    name: 'Q3 Enterprise Product Blast',
    template: 'Hello {Bpk/Ibu|Sdr} [Nama],\n\nKami dari {Acme Corp|Agensi Digital} ingin menawarkan {solusi hemat|promosi VIP} khusus pendaftaran hari ini!\n\nBalas *YES* untuk info detail.',
    targetGroup: 'VIP Customers list',
    placeholderName: 'John Doe'
  });

  const [previewText, setPreviewText] = useState('');

  // Automatically parses Spintax variables for live feedback window on the right
  useEffect(() => {
    let output = campaign.template;

    // Standard static replacement placeholder mock
    output = output.replace(/\[Nama\]/g, campaign.placeholderName);

    // Spintax dynamic solver wrapper (renders random option on cycle)
    const spintaxPattern = /\{([^{}]+)\}/g;
    while (spintaxPattern.test(output)) {
      output = output.replace(spintaxPattern, (match, wordsGroup) => {
        const words = wordsGroup.split('|');
        return words[0]; // defaults to first choice for preview, or cycles
      });
    }

    setPreviewText(output);
  }, [campaign.template, campaign.placeholderName]);

  const insertPlaceholder = (tag: string) => {
    setCampaign(prev => ({
      ...prev,
      template: prev.template + tag
    }));
  };

  return (
    <div className="w-full flex flex-col xl:flex-row gap-6">
      
      {/* 2.1 Campaign Settings and Message Editor */}
      <div className="flex-1 shrink-0 rounded-xl border border-slate-800 bg-slate-900/40 p-6 flex flex-col space-y-5">
        <div>
          <h2 className="text-xl font-bold text-slate-100 tracking-tight">Compose Broadcast Blast</h2>
          <p className="text-sm text-slate-400">Craft flexible anti-banned campaigns with randomized spintax variations.</p>
        </div>

        {/* Campaign Settings and Targets */}
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          <div className="flex flex-col space-y-1.5">
            <label className="text-xs font-bold text-slate-400 uppercase tracking-wider">Campaign Name</label>
            <input 
              type="text" 
              value={campaign.name}
              onChange={(e) => setCampaign({ ...campaign, name: e.target.value })}
              className="px-3.5 py-2 rounded-lg bg-slate-950 border border-slate-800 focus:border-indigo-500 text-sm font-medium text-slate-200 outline-none transition" 
            />
          </div>
          <div className="flex flex-col space-y-1.5">
            <label className="text-xs font-bold text-slate-400 uppercase tracking-wider">Audience Target Group</label>
            <select 
              value={campaign.targetGroup}
              onChange={(e) => setCampaign({ ...campaign, targetGroup: e.target.value })}
              className="px-3.5 py-2.5 rounded-lg bg-slate-950 border border-slate-800 focus:border-indigo-500 text-sm font-medium text-slate-200 outline-none transition"
            >
              <option>VIP Customers list</option>
              <option>Surakarta Hub Lead Base</option>
              <option>Cold Outreach Cohort A</option>
            </select>
          </div>
        </div>

        {/* Key Quick-Chips Helpers */}
        <div className="flex flex-col space-y-2">
          <span className="text-xs font-bold text-slate-400 uppercase tracking-wider">Insert Spintax Placeholders</span>
          <div className="flex flex-wrap gap-2 text-xs">
            <button 
              onClick={() => insertPlaceholder('[Nama]')}
              className="px-2.5 py-1.5 rounded bg-slate-850 hover:bg-indigo-500/10 hover:text-indigo-300 text-slate-300 font-medium transition"
            >
              👤 [Nama] (Contact Name)
            </button>
            <button 
              onClick={() => insertPlaceholder('{Selamat Pagi|Halo|Hi}')}
              className="px-2.5 py-1.5 rounded bg-slate-850 hover:bg-pink-500/10 hover:text-pink-300 text-slate-300 font-medium transition"
            >
              📝 {'{Selamat Pagi|Halo|Hi}'}
            </button>
            <button 
              onClick={() => insertPlaceholder('{Bpk/Ibu|Sdr}')}
              className="px-2.5 py-1.5 rounded bg-slate-850 hover:bg-cyan-500/10 hover:text-cyan-300 text-slate-300 font-medium transition"
            >
              👔 {'{Bpk/Ibu|Sdr}'}
            </button>
          </div>
        </div>

        {/* Text area for active spintax compose */}
        <div className="flex flex-col space-y-2">
          <div className="flex justify-between items-center">
            <label className="text-xs font-bold text-slate-400 uppercase tracking-wider flex items-center gap-1.5">
              <span>Dynamic Message Body</span>
              <span className="text-[10px] text-emerald-400 font-semibold px-1 rounded bg-emerald-500/10 border border-emerald-500/30">Spintax Engine Enabled</span>
            </label>
            <span className="text-xs font-mono text-slate-500">{campaign.template.length} chars</span>
          </div>
          <textarea 
            rows={6}
            value={campaign.template}
            onChange={(e) => setCampaign({ ...campaign, template: e.target.value })}
            className="p-4 rounded-xl bg-slate-950 border border-slate-800 focus:border-indigo-500 text-sm font-medium leading-relaxed font-mono text-slate-300 outline-none transition w-full resize-y"
            placeholder="Write dynamic message template..."
          />
        </div>

        {/* Launch Queue Dispatch Option */}
        <div className="pt-4 flex justify-between gap-4">
          <div className="flex flex-col justify-center">
            <span className="text-xs font-semibold text-slate-400">Estimated duration: ~1.5 hours</span>
            <span className="text-[10px] text-slate-500">Post message Jumble queue rate limit strictly applied.</span>
          </div>
          <button className="px-6 py-2.5 bg-gradient-to-r from-indigo-600 to-violet-600 hover:from-indigo-500 hover:to-violet-500 text-slate-100 font-bold rounded-lg text-sm tracking-wide shadow-lg transition duration-200">
            Enqueue Campaign Queue
          </button>
        </div>
      </div>

      {/* 2.2 IMMERSIVE LIVE WHATSAPP CHAT PREVIEW CONTAINER */}
      <div className="w-full xl:w-80 shrink-0 rounded-xl border border-slate-800 bg-slate-950/70 p-5 flex flex-col relative overflow-hidden h-[460px]">
        {/* Mock Whatsapp Mobile Header screen */}
        <div className="flex items-center gap-3 pb-3 border-b border-slate-900 bg-slate-900/40 -mx-5 px-5 -mt-5 pt-5 mb-4">
          <div className="w-9 h-9 rounded-full bg-indigo-500 flex items-center justify-center text-slate-100 font-bold text-xs shadow">
            WA
          </div>
          <div>
            <h4 className="text-xs font-bold text-slate-200">{campaign.placeholderName}</h4>
            <span className="text-[8px] text-emerald-400 font-medium">typing...</span>
          </div>
        </div>

        {/* Quick Mock control selector for changing preview user names */}
        <div className="mb-3 flex items-center gap-2">
          <span className="text-[9px] font-bold text-slate-500 uppercase tracking-wide">Preview Contact Name:</span>
          <input 
            type="text" 
            value={campaign.placeholderName} 
            onChange={(e) => setCampaign({ ...campaign, placeholderName: e.target.value })} 
            className="bg-slate-900/60 border border-slate-800 rounded px-1.5 py-0.5 text-[10px] font-mono text-indigo-400 max-w-[80px]"
          />
        </div>

        {/* Scrollable bubble view list */}
        <div className="flex-1 flex flex-col justify-end overflow-y-auto space-y-3 pb-2 select-none">
          {/* Outgoing WhatsApp Bubble container with proper background shading */}
          <div className="mr-6 self-start rounded-xl rounded-tl-none p-3.5 bg-slate-900 border border-slate-800 text-xs text-slate-300 leading-relaxed max-w-[85%] relative shadow-md">
            <span>Hi {campaign.placeholderName}, is this Acme Corp sales? Any discount options valid today?</span>
            <span className="block text-[8px] text-right text-slate-500 mt-1 font-mono">10:45 AM</span>
          </div>

          <div className="ml-6 self-end rounded-xl rounded-tr-none p-3.5 bg-emerald-950/60 border border-emerald-900/50 text-xs text-slate-200 leading-relaxed max-w-[85%] relative shadow-sm">
            <p className="whitespace-pre-line">{previewText || "Greeting text..."}</p>
            <span className="block text-[8px] text-right text-emerald-500 mt-1.5 font-mono">
              10:46 AM ✔✔
            </span>
          </div>
        </div>
      </div>

    </div>
  );
};
