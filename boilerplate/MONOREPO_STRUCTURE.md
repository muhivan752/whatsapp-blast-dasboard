# Monorepo Project Structure

This monorepo is configured using **pnpm workspaces** (or Yarn / npm Workspaces) to decouple the main API backend, high-performance Baileys gateway worker node, and the interactive frontend dashboard.

```text
whatsapp-omnichannel-monorepo/
├── package.json
├── pnpm-workspace.yaml
├── README.md
├── apps/
│   ├── backend-api/
│   │   ├── package.json
│   │   ├── tsconfig.json
│   │   ├── prisma/
│   │   │   └── schema.prisma        <-- (Delivered) PostgreSQL Database Schema
│   │   └── src/
│   │       ├── server.ts            <-- Fastify/Express Core Server API
│   │       ├── controllers/
│   │       │   ├── instance.controller.ts
│   │       │   └── campaign.controller.ts
│   │       └── routes/
│   │           └── api.ts
│   │
│   ├── whatsapp-gateway/
│   │   ├── package.json
│   │   ├── tsconfig.json
│   │   └── src/
│   │       ├── authState.ts         <-- (Delivered) Custom Stateless Prisma Session Provider
│   │       ├── instanceManager.ts   <-- (Delivered) Baileys Socket Manager & Anti-Banned Wrapper
│   │       ├── worker.ts            <-- (Delivered) BullMQ Rate-Limiting Queue Worker
│   │       └── utils/
│   │           └── spintax.ts       <-- (Delivered inside Manager) Spintax & Gaussian Jitter
│   │
│   └── frontend-dashboard/
│       ├── package.json
│       ├── next.config.js
│       ├── tailwind.config.js
│       └── src/
│           ├── app/
│           │   ├── layout.tsx
│           │   └── page.tsx
│           └── components/
│               └── dashboardComponents.tsx <-- (Delivered) Next.js Card Grid & Campaign Builder
```

## Architectural Highlights

1. **Decoupled API & Gateway**: The Gateway handles heavy Node.js event-loop operations like WebSocket socket listening, QR code stream conversions, and background jobs. This leaves the Main API server available for zero-latency HTTP routing.
2. **Stateless Scaling**: The Baileys `authState` is persisted inside PostgreSQL via Prisma. Reconnections don't rely on local ephemeral files, enabling gateway clustering.
3. **Queue-Driven Rate Limiting**: All messaging campaigns use BullMQ (backed by Redis) which respects the instance's rate limiting and simulates realistic user composing interactions.
