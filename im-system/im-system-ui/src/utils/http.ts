import axios, {
  AxiosError,
  type AxiosInstance,
  type AxiosRequestConfig,
  type InternalAxiosRequestConfig,
} from "axios";
import { ElMessage } from "element-plus";
import { appConfig } from "@/config/app";
import { i18n } from "@/i18n";
import { useAuthStore } from "@/stores/auth";
import { unwrapApiResponse } from "@/utils/api-response";
import { forceLogoutToLogin, isAccountDisabledMessage } from "@/utils/auth-session";
import { buildApiSignatureHeaders } from "@/utils/api-signature";
import { wait } from "@/utils/helpers";
import { randomUuid } from "@/utils/random";
import {
  decryptResponse,
  encryptBody,
  isEncryptedResponse,
  isEncryptSession,
} from "@/utils/rsa-crypto";

interface ExtendedRequestConfig extends AxiosRequestConfig {
  requestKey?: string;
  cancelPrevious?: boolean;
  retry?: number;
  silentError?: boolean;
  /** SSE 流式请求：不挂载全局 Abort、响应不解包 ApiResponse */
  sseStream?: boolean;
  /** 响应解密用 AES 会话密钥（与 encryptBody 返回的 aesKey 配对） */
  hybridDecrypt?: CryptoKey;
  /** 是否加密请求体；false 时仅发握手载荷建立会话 */
  encryptRequest?: boolean;
}

const pendingControllers = new Map<string, AbortController>();
const REQUEST_ID_HEADER = "X-Request-Id";
const RETRY_DELAY_MS = 300;

function resolveRequestKey(config: ExtendedRequestConfig): string {
  return `${config.method || "get"}:${config.url || ""}`;
}

function cleanupPendingRequest(config?: ExtendedRequestConfig) {
  const requestKey = config?.requestKey || resolveRequestKey(config || {});
  pendingControllers.delete(requestKey);
}

/** cancelPrevious 只会终止同 requestKey 的旧请求，新请求始终保留自己的 controller。 */
function attachAbortController(
  config: InternalAxiosRequestConfig & ExtendedRequestConfig,
) {
  const requestKey = config.requestKey || resolveRequestKey(config);
  if (config.cancelPrevious) {
    pendingControllers.get(requestKey)?.abort("cancel_previous_request");
  }

  const controller = new AbortController();
  config.signal = controller.signal;
  pendingControllers.set(requestKey, controller);
}

function sanitizeErrorMessage(message: string): string {
  const trimmed = message.trim();
  if (!trimmed.includes("Validation failed for argument")) {
    return trimmed;
  }
  const fieldErrors = [...trimmed.matchAll(/default message \[([^\]]+)]/g)].map((m) => m[1]);
  if (fieldErrors.length > 0) {
    return fieldErrors.join("；");
  }
  return i18n.global.t("validation.requestInvalid");
}

function resolveErrorPayload(error: AxiosError) {
  return error.response?.data as
    | { success?: boolean; code?: string; message?: string; error?: string }
    | undefined;
}

function resolveErrorMessage(error: AxiosError): string {
  const payload = resolveErrorPayload(error);
  if (payload?.message) {
    return sanitizeErrorMessage(payload.message);
  }
  return (
    payload?.error ||
    sanitizeErrorMessage(error.message || "") ||
    i18n.global.t("common.requestFailed")
  );
}

async function handleAuthFailure(error: AxiosError, message: string) {
  const payload = resolveErrorPayload(error);
  const status = error.response?.status;
  if (isAccountDisabledMessage(message, payload?.code)) {
    await forceLogoutToLogin("account_disabled");
    return;
  }
  if (status === 401 && useAuthStore().isAuthenticated) {
    await forceLogoutToLogin("session_expired");
  }
}

function shouldRetry(
  error: AxiosError,
  config?: ExtendedRequestConfig,
): boolean {
  if (!config || !config.retry) {
    return false;
  }
  if (config.method && !["get", "head"].includes(config.method.toLowerCase())) {
    return false;
  }
  return !error.response || error.response.status >= 500;
}

function createHttpClient(): AxiosInstance {
  const instance = axios.create({
    baseURL: appConfig.apiBaseUrl,
    timeout: appConfig.httpTimeout,
  });

  instance.interceptors.request.use(async (config: InternalAxiosRequestConfig) => {
    const authStore = useAuthStore();
    const requestConfig = config as InternalAxiosRequestConfig &
      ExtendedRequestConfig;
    if (!requestConfig.sseStream) {
      attachAbortController(requestConfig);
    }
    requestConfig.headers.set(REQUEST_ID_HEADER, randomUuid());
    if (/^\d+$/.test(String(authStore.profile.userId))) {
      requestConfig.headers.set("X-User-Id", String(authStore.profile.userId));
    }

    if (authStore.token) {
      requestConfig.headers.set("Authorization", `Bearer ${authStore.token}`);
    }

    // 接口签名（开启时）：对 METHOD + 路径 + 时间戳 + 随机串签名，防篡改/防重放。
    const signature = await buildApiSignatureHeaders(
      requestConfig.method || "get",
      requestConfig.url || "",
    );
    if (signature) {
      for (const [name, value] of Object.entries(signature)) {
        requestConfig.headers.set(name, value);
      }
    }

    return requestConfig;
  });

  instance.interceptors.response.use(
    async (response) => {
      cleanupPendingRequest(response.config as ExtendedRequestConfig);
      const config = response.config as ExtendedRequestConfig;
      if (config.sseStream) {
        return response;
      }
      if (config.hybridDecrypt && isEncryptedResponse(response.data)) {
        response.data = await decryptResponse(config.hybridDecrypt, response.data);
      }
      try {
        return unwrapApiResponse(response.data);
      } catch (error) {
        const message =
          error instanceof Error
            ? error.message
            : i18n.global.t("common.requestFailed");
        const config = response.config as ExtendedRequestConfig;
        const payload = response.data as { code?: string } | undefined;
        if (!config.silentError && !isAccountDisabledMessage(message, payload?.code)) {
          ElMessage.error(message);
        }
        return Promise.reject(error);
      }
    },
    async (error: AxiosError) => {
      const requestConfig = (error.config || {}) as ExtendedRequestConfig;
      cleanupPendingRequest(requestConfig);

      if (shouldRetry(error, requestConfig)) {
        requestConfig.retry = (requestConfig.retry || 0) - 1;
        await wait(RETRY_DELAY_MS);
        return instance(requestConfig);
      }

      const message = resolveErrorMessage(error);
      await handleAuthFailure(error, message);
      if (!requestConfig.silentError && message !== "canceled") {
        const authStore = useAuthStore();
        const skipToast =
          isAccountDisabledMessage(message, resolveErrorPayload(error)?.code) ||
          (error.response?.status === 401 && !authStore.isAuthenticated);
        if (!skipToast) {
          ElMessage.error(message);
        }
      }
      return Promise.reject(new Error(message));
    },
  );

  return instance;
}

export const http = createHttpClient();

export function request<T = unknown>(
  config: ExtendedRequestConfig,
): Promise<T> {
  return http(config) as Promise<T>;
}

/** 混合加密请求：响应为 {iv,d} 时用同一会话密钥解密。 */
export async function secureRequest<T = unknown>(
  config: ExtendedRequestConfig,
): Promise<T> {
  const encryptRequest = config.encryptRequest !== false;
  const payload = config.data ?? {};
  const encrypted = await encryptBody(encryptRequest ? payload : {});
  if (!isEncryptSession(encrypted)) {
    return request<T>({ ...config, data: encryptRequest ? encrypted : payload });
  }
  return request<T>({
    ...config,
    data: encrypted.data,
    hybridDecrypt: encrypted.aesKey,
  });
}

export function cancelRequest(requestKey: string) {
  pendingControllers.get(requestKey)?.abort("manual_cancel");
  pendingControllers.delete(requestKey);
}
