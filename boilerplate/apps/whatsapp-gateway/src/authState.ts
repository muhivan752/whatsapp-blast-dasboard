import { 
  AuthenticationState, 
  AuthenticationCreds, 
  SignalDataTypeMap, 
  initAuthCreds, 
  BufferJSON 
} from '@whiskeysockets/baileys';
import { PrismaClient } from '@prisma/client';

/**
 * Custom Prisma-based session state provider for Baileys WhatsApp Web library.
 * Eliminates local multi-file disk dependency, allowing seamless horizontal scaling on cloud infrastructure.
 */
export async function usePrismaAuthState(
  prisma: PrismaClient,
  instanceId: string
): Promise<{ state: AuthenticationState; saveCreds: () => Promise<void> }> {

  // Fetch or initialize credentials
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

  // Save changes to primary credentials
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
            if (type === 'app-state-sync-key' && parsed) {
              parsed = parsed; // Add custom post-processing if necessary
            }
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
                // Delete cleared credentials/keys
                transactions.push(
                  prisma.whatsappSession.deleteMany({
                    where: {
                      instanceId,
                      category,
                      keyId
                    }
                  })
                );
              } else {
                // Update or create existing credentials/keys
                transactions.push(
                  prisma.whatsappSession.upsert({
                    where: {
                      instanceId_category_keyId: {
                        instanceId,
                        category,
                        keyId
                      }
                    },
                    update: { value: valueStr },
                    create: {
                      instanceId,
                      category,
                      keyId,
                      value: valueStr
                    }
                  })
                );
              }
            }
          }

          if (transactions.length > 0) {
            // Batch operations in a single atomic transaction
            await prisma.$transaction(transactions);
          }
        }
      }
    },
    saveCreds
  };
}
