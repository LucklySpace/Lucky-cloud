/**
 * 接口级混合加密（与后端 @Encrypted + HybridCrypto 对齐）。
 */
import { appConfig } from "@/config/app";

interface PublicKeyInfo {
  enabled: boolean;
  algorithm: string;
  kid?: string;
  publicKey: string;
}

export interface EncryptedPayload {
  kid?: string;
  k: string;
  iv: string;
  d: string;
}

export interface EncryptedResponsePayload {
  iv: string;
  d: string;
}

export interface EncryptSession {
  data: EncryptedPayload;
  aesKey: CryptoKey;
}

let infoPromise: Promise<PublicKeyInfo> | null = null;
let rsaKey: CryptoKey | null = null;
let rsaKeyMaterial = "";

function bytesToBase64(buf: ArrayBuffer | Uint8Array): string {
  const bytes = buf instanceof Uint8Array ? buf : new Uint8Array(buf);
  let bin = "";
  for (let i = 0; i < bytes.length; i++) {
    bin += String.fromCharCode(bytes[i]);
  }
  return btoa(bin);
}

function base64ToBytes(b64: string): Uint8Array {
  const bin = atob(b64);
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) {
    bytes[i] = bin.charCodeAt(i);
  }
  return bytes;
}

async function loadInfo(): Promise<PublicKeyInfo> {
  if (!infoPromise) {
    infoPromise = fetch(`${appConfig.apiBaseUrl}/system/auth/api/v1/auth/crypto/public-key`)
      .then((response) => (response.ok ? response.json() : null))
      .then((body) => {
        const data =
          body && typeof body === "object" && "data" in body ? body.data : body;
        return (data as PublicKeyInfo) || {
          enabled: false,
          algorithm: "",
          kid: "",
          publicKey: "",
        };
      })
      .catch(() => ({ enabled: false, algorithm: "", kid: "", publicKey: "" }));
  }
  return infoPromise;
}

async function importRsaKey(publicKeyB64: string): Promise<CryptoKey> {
  if (rsaKey && rsaKeyMaterial === publicKeyB64) {
    return rsaKey;
  }
  rsaKeyMaterial = publicKeyB64;
  rsaKey = await crypto.subtle.importKey(
    "spki",
    base64ToBytes(publicKeyB64),
    { name: "RSA-OAEP", hash: "SHA-256" },
    false,
    ["encrypt"],
  );
  return rsaKey;
}

export function isEncryptSession<T>(
  value: T | EncryptSession,
): value is EncryptSession {
  return !!value && typeof value === "object" && "aesKey" in value && "data" in value;
}

export function isEncryptedResponse(
  data: unknown,
): data is EncryptedResponsePayload {
  return (
    !!data &&
    typeof data === "object" &&
    "iv" in data &&
    "d" in data &&
    !("success" in data) &&
    !("k" in data)
  );
}

export async function encryptBody<T>(
  payload: T,
): Promise<T | EncryptSession> {
  const info = await loadInfo();
  if (!info.enabled || !info.publicKey) {
    return payload;
  }

  const aesKey = await crypto.subtle.generateKey(
    { name: "AES-GCM", length: 256 },
    true,
    ["encrypt", "decrypt"],
  );
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const plaintext = new TextEncoder().encode(JSON.stringify(payload));
  const ciphertext = await crypto.subtle.encrypt({ name: "AES-GCM", iv }, aesKey, plaintext);
  const rawAesKey = await crypto.subtle.exportKey("raw", aesKey);
  const wrappedKey = await crypto.subtle.encrypt(
    { name: "RSA-OAEP" },
    await importRsaKey(info.publicKey),
    rawAesKey,
  );

  return {
    data: {
      kid: info.kid || undefined,
      k: bytesToBase64(wrappedKey),
      iv: bytesToBase64(iv),
      d: bytesToBase64(ciphertext),
    },
    aesKey,
  };
}

export async function decryptResponse<T>(
  aesKey: CryptoKey,
  payload: EncryptedResponsePayload,
): Promise<T> {
  const plain = await crypto.subtle.decrypt(
    { name: "AES-GCM", iv: base64ToBytes(payload.iv) },
    aesKey,
    base64ToBytes(payload.d),
  );
  return JSON.parse(new TextDecoder().decode(plain)) as T;
}
