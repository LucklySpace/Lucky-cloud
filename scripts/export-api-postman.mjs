import { existsSync, mkdirSync, readFileSync, writeFileSync } from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(__dirname, "..");
const outDir = path.join(root, "docs", "api");

const modules = [
  {
    name: "auth",
    title: "Auth",
    gatewayPrefix: "auth",
    controllers: [
      "im-auth/im-auth-service/src/main/java/com/xy/lucky/auth/controller/AuthController.java",
      "im-auth/im-auth-service/src/main/java/com/xy/lucky/auth/controller/OAuth2Controller.java",
    ],
  },
  {
    name: "business",
    title: "Business",
    gatewayPrefix: "business",
    controllers: [
      "im-business/im-business-service/src/main/java/com/xy/lucky/business/controller/UserController.java",
      "im-business/im-business-service/src/main/java/com/xy/lucky/business/controller/GroupController.java",
      "im-business/im-business-service/src/main/java/com/xy/lucky/business/controller/RelationshipController.java",
      "im-business/im-business-service/src/main/java/com/xy/lucky/business/controller/ChatController.java",
      "im-business/im-business-service/src/main/java/com/xy/lucky/business/controller/StickerController.java",
    ],
  },
  {
    name: "message",
    title: "Message",
    gatewayPrefix: "message",
    controllers: [
      "im-message/im-message-service/src/main/java/com/xy/lucky/message/controller/MessageController.java",
    ],
  },
  {
    name: "leaf",
    title: "Leaf",
    gatewayPrefix: "gen",
    controllers: [
      "im-leaf/im-leaf-service/src/main/java/com/xy/lucky/leaf/controller/IdController.java",
    ],
  },
  {
    name: "oss",
    title: "OSS",
    gatewayPrefix: "oss",
    controllers: [
      "im-oss/im-oss-service/src/main/java/com/xy/lucky/oss/controller/FileController.java",
      "im-oss/im-oss-service/src/main/java/com/xy/lucky/oss/controller/MediaController.java",
    ],
  },
  {
    name: "database",
    title: "Database",
    gatewayPrefix: "database",
    controllers: [
      "im-database/im-database-service/src/main/java/com/xy/lucky/database/web/controller/ImSystemNoticeUserController.java",
      "im-database/im-database-service/src/main/java/com/xy/lucky/database/web/controller/ImGroupController.java",
      "im-database/im-database-service/src/main/java/com/xy/lucky/database/web/controller/IMOutboxController.java",
      "im-database/im-database-service/src/main/java/com/xy/lucky/database/web/controller/ImGroupInviteRequestController.java",
      "im-database/im-database-service/src/main/java/com/xy/lucky/database/web/controller/ImGroupNoticeController.java",
      "im-database/im-database-service/src/main/java/com/xy/lucky/database/web/controller/ImUserDataController.java",
      "im-database/im-database-service/src/main/java/com/xy/lucky/database/web/controller/ImUserController.java",
      "im-database/im-database-service/src/main/java/com/xy/lucky/database/web/controller/ImSessionController.java",
      "im-database/im-database-service/src/main/java/com/xy/lucky/database/web/controller/ImFriendshipController.java",
      "im-database/im-database-service/src/main/java/com/xy/lucky/database/web/controller/ImChatController.java",
      "im-database/im-database-service/src/main/java/com/xy/lucky/database/web/controller/ImSystemNoticeController.java",
      "im-database/im-database-service/src/main/java/com/xy/lucky/database/web/controller/ImPrivateMessageController.java",
      "im-database/im-database-service/src/main/java/com/xy/lucky/database/web/controller/ImGroupMemberController.java",
      "im-database/im-database-service/src/main/java/com/xy/lucky/database/web/controller/ImGroupMessageController.java",
      "im-database/im-database-service/src/main/java/com/xy/lucky/database/web/controller/ImFriendShipRequestController.java",
      "im-database/im-database-service/src/main/java/com/xy/lucky/database/web/controller/ImGroupExtController.java",
      "im-database/im-database-service/src/main/java/com/xy/lucky/database/web/controller/ImSessionReadCursorController.java",
    ],
  },
];

const METHOD_ANNOTATIONS = {
  GetMapping: "GET",
  PostMapping: "POST",
  PutMapping: "PUT",
  DeleteMapping: "DELETE",
  PatchMapping: "PATCH",
  RequestMapping: "GET",
};

const routeExamples = {
  userId: "{{userId}}",
  ownerId: "{{userId}}",
  fromId: "{{userId}}",
  operatorId: "{{userId}}",
  targetId: "{{targetUserId}}",
  targetUserId: "{{targetUserId}}",
  friendId: "{{targetUserId}}",
  toId: "{{targetUserId}}",
  groupId: "{{groupId}}",
  sessionId: "{{sessionId}}",
  chatId: "{{sessionId}}",
  messageId: "{{messageId}}",
  packId: "{{packId}}",
  emojiId: "{{emojiId}}",
  identifier: "{{identifier}}",
  phone: "{{phone}}",
  qrCode: "{{qrCode}}",
  key: "default",
  type: "snowflake",
  count: "10",
  version: "{{version}}",
  id: "{{id}}",
};

const bodyByPath = [
  [/\/auth\/login$/, { authType: "form", username: "{{userId}}", password: "{{password}}" }],
  [/\/auth\/qrcode\/scan$/, { qrCode: "{{qrCode}}", userId: "{{userId}}" }],
  [/\/auth\/password$/, { oldPassword: "{{oldPassword}}", newPassword: "{{newPassword}}" }],
  [/\/oauth2\/token$/, { grantType: "authorization_code", code: "{{oauthCode}}", redirectUri: "{{redirectUri}}", codeVerifier: "{{codeVerifier}}" }],
  [/\/message\/single$/, { message: { fromId: "{{userId}}", toId: "{{targetUserId}}", messageContentType: 1, messageBody: { text: "hello" }, messageTempId: "{{$guid}}" } }],
  [/\/message\/group$/, { message: { fromId: "{{userId}}", groupId: "{{groupId}}", messageContentType: 1, messageBody: { text: "hello group" }, messageTempId: "{{$guid}}" } }],
  [/\/message\/media\/video$/, { message: { fromId: "{{userId}}", toId: "{{targetUserId}}", messageBody: { action: "invite" }, messageTempId: "{{$guid}}" } }],
  [/\/message\/recall$/, { action: { messageId: "{{messageId}}", chatType: 1, operatorId: "{{userId}}" } }],
  [/\/message\/ack$/, { messageId: "{{messageId}}" }],
  [/\/message\/(single|group)\/list$/, { chatType: 1, sessionId: "{{sessionId}}", userId: "{{userId}}", minSequence: 0, limit: 100 }],
  [/\/group\/create$/, { ownerId: "{{userId}}", groupName: "测试群", memberIds: ["{{targetUserId}}"] }],
  [/\/group\/invite$/, { groupId: "{{groupId}}", operatorId: "{{userId}}", memberIds: ["{{targetUserId}}"] }],
  [/\/group\/member$/, { groupId: "{{groupId}}", userId: "{{userId}}" }],
  [/\/group\/approve$/, { inviteId: "{{id}}", groupId: "{{groupId}}", operatorId: "{{userId}}", approved: true }],
  [/\/group\/invite\/list$/, { groupId: "{{groupId}}", userId: "{{userId}}", status: 0 }],
  [/\/group\/info$/, { groupId: "{{groupId}}", userId: "{{userId}}" }],
  [/\/group\/update$/, { groupId: "{{groupId}}", operatorId: "{{userId}}", groupName: "新群名" }],
  [/\/group\/quit$/, { groupId: "{{groupId}}", userId: "{{userId}}" }],
  [/\/group\/member\/kick$/, { groupId: "{{groupId}}", operatorId: "{{userId}}", targetUserId: "{{targetUserId}}" }],
  [/\/group\/member\/setAdmin$/, { groupId: "{{groupId}}", operatorId: "{{userId}}", targetUserId: "{{targetUserId}}", admin: true }],
  [/\/group\/transferOwner$/, { groupId: "{{groupId}}", operatorId: "{{userId}}", targetUserId: "{{targetUserId}}" }],
  [/\/group\/setJoinMode$/, { groupId: "{{groupId}}", operatorId: "{{userId}}", joinMode: 1 }],
  [/\/group\/member\/mute$/, { groupId: "{{groupId}}", operatorId: "{{userId}}", targetUserId: "{{targetUserId}}", mute: true, muteDuration: 300 }],
  [/\/group\/member\/update$/, { groupId: "{{groupId}}", userId: "{{userId}}", alias: "群昵称" }],
  [/\/group\/muteAll$/, { groupId: "{{groupId}}", operatorId: "{{userId}}", muteAll: true }],
  [/\/group\/dismiss$/, { groupId: "{{groupId}}", operatorId: "{{userId}}" }],
  [/\/group\/announcement$/, { groupId: "{{groupId}}", operatorId: "{{userId}}", announcement: "群公告" }],
  [/\/relationship\/getFriendInfo$/, { userId: "{{userId}}", friendId: "{{targetUserId}}" }],
  [/\/relationship\/search\/getFriendInfoList$/, { userId: "{{userId}}", keyword: "{{targetUserId}}" }],
  [/\/relationship\/requestContact$/, { fromId: "{{userId}}", toId: "{{targetUserId}}", remark: "hello" }],
  [/\/relationship\/approveContact$/, { requestId: "{{id}}", userId: "{{userId}}", approved: true }],
  [/\/relationship\/deleteFriendById$/, { userId: "{{userId}}", friendId: "{{targetUserId}}" }],
  [/\/relationship\/updateFriendRemark$/, { userId: "{{userId}}", friendId: "{{targetUserId}}", remark: "备注" }],
  [/\/chat\/list$/, { ownerId: "{{userId}}", limit: 100 }],
  [/\/chat\/read$/, { ownerId: "{{userId}}", sessionId: "{{sessionId}}", chatType: 1, readSeq: 0 }],
  [/\/chat\/create$/, { ownerId: "{{userId}}", sessionId: "{{sessionId}}", chatType: 1 }],
  [/\/chat\/update$/, { ownerId: "{{userId}}", sessionId: "{{sessionId}}", top: false, notification: 0 }],
  [/\/chat\/clear$/, { ownerId: "{{userId}}", sessionId: "{{sessionId}}", chatType: 1 }],
  [/\/user\/(list|create|update|delete)$/, { userId: "{{userId}}", name: "测试用户", mobile: "{{phone}}" }],
  [/\/database\//, { id: "{{id}}" }],
  [/\/multipart\/init$/, { identifier: "{{identifier}}", filename: "demo.txt", size: 1024, contentType: "text/plain" }],
];

function stripComments(text) {
  return text.replace(/\/\*[\s\S]*?\*\//g, "").replace(/\/\/.*$/gm, "");
}

function parseAnnotationArgs(raw) {
  if (!raw) return [];
  const trimmed = raw.trim();
  const quoted = [...trimmed.matchAll(/"([^"]+)"/g)].map((m) => m[1]);
  if (quoted.length) return quoted;
  return [];
}

function splitPathVariants(paths) {
  if (!paths.length) return [""];
  const versioned = paths.find((p) => p.includes("{version}"));
  return [versioned ?? paths[0]];
}

function normalizeControllerPath(p) {
  return p.replace("{version}", "{{version}}");
}

function joinUrl(...parts) {
  return parts
    .filter((p) => p != null && String(p).length > 0)
    .join("/")
    .replace(/\/+/g, "/")
    .replace(":/", "://");
}

function extractClassName(text, file) {
  const match = text.match(/class\s+(\w+)/);
  return match?.[1] ?? path.basename(file, ".java");
}

function extractOperation(lines, index) {
  const readAnnotation = (start) => {
    let block = "";
    for (let i = start; i < Math.min(lines.length, start + 5); i++) {
      block += `${lines[i]}\n`;
      if (lines[i].includes(")")) break;
    }
    return block;
  };

  let block = "";
  for (let i = index; i < Math.min(lines.length, index + 8); i++) {
    if (i > index && parseMappingAnnotation(lines[i])) break;
    if (/\b(public|protected|private)\s+/.test(lines[i])) break;
    if (lines[i].includes("@Operation")) {
      block = readAnnotation(i);
      break;
    }
  }
  if (!block) {
    for (let i = index - 1; i >= Math.max(0, index - 8); i--) {
      if (parseMappingAnnotation(lines[i])) break;
      if (lines[i].includes("@Operation")) {
        block = readAnnotation(i);
        break;
      }
    }
  }
  const summary = block.match(/summary\s*=\s*"([^"]+)"/)?.[1];
  const description = block.match(/description\s*=\s*"([^"]+)"/)?.[1];
  return { summary, description };
}

function parseMappingAnnotation(line) {
  const match = line.match(/@(GetMapping|PostMapping|PutMapping|DeleteMapping|PatchMapping|RequestMapping)\s*(?:\((.*)\))?/);
  if (!match) return null;
  return {
    annotation: match[1],
    method: METHOD_ANNOTATIONS[match[1]],
    paths: parseAnnotationArgs(match[2] ?? ""),
  };
}

function extractMethodSignature(lines, index) {
  let signature = "";
  for (let i = index + 1; i < Math.min(lines.length, index + 12); i++) {
    signature += `${lines[i].trim()} `;
    if (lines[i].includes("{")) break;
  }
  return signature;
}

function extractMethodName(signature) {
  const match = signature.match(/\b(public|protected|private)\s+[\w<>\[\], ?]+\s+(\w+)\s*\(/);
  if (match) return match[2];
  const fallback = signature.match(/\s(\w+)\s*\(/);
  return fallback?.[1] ?? "request";
}

function extractRequestParamNames(signature) {
  const names = [];
  for (const match of signature.matchAll(/@RequestParam(?:\([^)]*"([^"]+)"[^)]*\))?\s+(?:[\w<>?,\s]+\s+)?(\w+)/g)) {
    names.push(match[1] || match[2]);
  }
  for (const match of signature.matchAll(/@PathVariable(?:\([^)]*"([^"]+)"[^)]*\))?\s+(?:[\w<>?,\s]+\s+)?(\w+)/g)) {
    names.push(match[1] || match[2]);
  }
  for (const match of signature.matchAll(/@RequestHeader(?:\([^)]*name\s*=\s*"([^"]+)"[^)]*\)|\([^)]*"([^"]+)"[^)]*\))\s+(?:[\w<>?,\s]+\s+)?(\w+)/g)) {
    names.push(match[1] || match[2] || match[3]);
  }
  return [...new Set(names)].filter(Boolean);
}

function hasBody(signature, method, fullPath) {
  if (signature.includes("@RequestBody")) return true;
  if (method === "GET" || method === "DELETE") return false;
  if (/\/(upload|md5)$/.test(fullPath) || signature.includes("MultipartFile")) return false;
  return true;
}

function hasFormData(signature, fullPath) {
  return signature.includes("MultipartFile") || /\/(upload|md5)$/.test(fullPath);
}

function exampleValue(name) {
  return routeExamples[name] ?? `{{${name}}}`;
}

function bodyExample(fullPath) {
  const matched = bodyByPath.find(([pattern]) => pattern.test(fullPath));
  return matched ? matched[1] : { id: "{{id}}" };
}

function itemForEndpoint(moduleDef, endpoint) {
  const rawPath = `/${joinUrl(moduleDef.gatewayPrefix, endpoint.path)}`;
  const queryNames = endpoint.queryNames.filter((name) => !rawPath.includes(`{${name}}`) && !rawPath.includes(`{{${name}}}`));
  const url = {
    raw: `{{gatewayBaseUrl}}${rawPath}${queryNames.length ? `?${queryNames.map((name) => `${name}=${exampleValue(name)}`).join("&")}` : ""}`,
    host: ["{{gatewayBaseUrl}}"],
    path: rawPath.split("/").filter(Boolean),
    query: queryNames.map((name) => ({ key: name, value: exampleValue(name), description: "由 Controller 参数推断" })),
  };

  const headers = [
    { key: "Authorization", value: "Bearer {{accessToken}}", type: "text" },
    { key: "X-User-Id", value: "{{userId}}", type: "text" },
    { key: "X-Nonce", value: "{{$guid}}", type: "text" },
    { key: "X-Timestamp", value: "{{$timestamp}}000", type: "text" },
    { key: "Accept-Language", value: "zh-CN", type: "text" },
  ];

  const request = {
    method: endpoint.method,
    header: headers,
    url,
    description: endpoint.description || endpoint.summary || endpoint.methodName,
  };

  if (endpoint.formData) {
    request.body = {
      mode: "formdata",
      formdata: [
        { key: "identifier", value: "{{identifier}}", type: "text" },
        { key: "file", type: "file", src: "" },
      ],
    };
  } else if (endpoint.body) {
    request.header.push({ key: "Content-Type", value: "application/json", type: "text" });
    request.body = {
      mode: "raw",
      raw: JSON.stringify(bodyExample(rawPath), null, 2),
      options: { raw: { language: "json" } },
    };
  }

  return {
    name: `${endpoint.method} ${endpoint.summary || endpoint.path}`,
    request,
    response: [],
  };
}

function parseController(moduleDef, controllerPath) {
  const abs = path.join(root, controllerPath);
  if (!existsSync(abs)) throw new Error(`Controller not found: ${controllerPath}`);
  const text = stripComments(readFileSync(abs, "utf8"));
  const lines = text.split(/\r?\n/);
  const className = extractClassName(text, controllerPath);
  let classPaths = [""];
  for (const line of lines) {
    const mapping = parseMappingAnnotation(line);
    if (mapping?.annotation === "RequestMapping" && line.includes("@RequestMapping")) {
      classPaths = splitPathVariants(mapping.paths).map(normalizeControllerPath);
      break;
    }
  }

  const endpoints = [];
  for (let i = 0; i < lines.length; i++) {
    const mapping = parseMappingAnnotation(lines[i]);
    if (!mapping || (mapping.annotation === "RequestMapping" && !lines[i].trim().startsWith("@RequestMapping"))) continue;
    if (lines[i].includes("class ")) continue;
    const signature = extractMethodSignature(lines, i);
    if (!signature.includes("(")) continue;
    if (/\bclass\s+\w+/.test(signature)) continue;
    const methodName = extractMethodName(signature);
    const operation = extractOperation(lines, i);
    const methodPaths = splitPathVariants(mapping.paths);
    for (const classPath of classPaths) {
      for (const methodPath of methodPaths) {
        const fullPath = joinUrl(classPath, normalizeControllerPath(methodPath));
        endpoints.push({
          controller: className,
          methodName,
          method: mapping.method,
          path: fullPath,
          summary: operation.summary,
          description: operation.description,
          queryNames: extractRequestParamNames(signature),
          body: hasBody(signature, mapping.method, fullPath),
          formData: hasFormData(signature, fullPath),
        });
      }
    }
  }
  return { className, endpoints };
}

function buildCollection() {
  const folders = [];
  const rows = [];
  for (const moduleDef of modules) {
    const controllerFolders = [];
    for (const controller of moduleDef.controllers) {
      const parsed = parseController(moduleDef, controller);
      const items = parsed.endpoints.map((endpoint) => {
        rows.push({ module: moduleDef.name, controller: parsed.className, ...endpoint });
        return itemForEndpoint(moduleDef, endpoint);
      });
      controllerFolders.push({ name: parsed.className, item: items });
    }
    folders.push({ name: moduleDef.title, item: controllerFolders });
  }

  const collection = {
    info: {
      name: "Lucky Cloud IM APIs",
      description: "Generated from lucky-cloud backend controllers. Importable by Postman and Apipost.",
      schema: "https://schema.getpostman.com/json/collection/v2.1.0/collection.json",
    },
    item: folders,
    variable: [
      { key: "gatewayBaseUrl", value: "http://localhost:9191" },
      { key: "version", value: "v1" },
    ],
    auth: {
      type: "bearer",
      bearer: [{ key: "token", value: "{{accessToken}}", type: "string" }],
    },
  };
  return { collection, rows };
}

function buildEnvironment() {
  return {
    name: "Lucky Cloud Local",
    values: [
      { key: "gatewayBaseUrl", value: "http://localhost:9191", enabled: true },
      { key: "version", value: "v1", enabled: true },
      { key: "accessToken", value: "", enabled: true },
      { key: "refreshToken", value: "", enabled: true },
      { key: "userId", value: "10001", enabled: true },
      { key: "targetUserId", value: "10002", enabled: true },
      { key: "groupId", value: "676107062651912192", enabled: true },
      { key: "sessionId", value: "676107062651912192", enabled: true },
      { key: "messageId", value: "675677456325148672", enabled: true },
      { key: "identifier", value: "demo-md5", enabled: true },
      { key: "phone", value: "13800138000", enabled: true },
      { key: "password", value: "123456", enabled: true },
      { key: "oldPassword", value: "123456", enabled: true },
      { key: "newPassword", value: "1234567", enabled: true },
      { key: "qrCode", value: "qr-demo", enabled: true },
      { key: "packId", value: "1", enabled: true },
      { key: "emojiId", value: "1", enabled: true },
      { key: "id", value: "1", enabled: true },
      { key: "oauthCode", value: "", enabled: true },
      { key: "redirectUri", value: "http://localhost/callback", enabled: true },
      { key: "codeVerifier", value: "", enabled: true },
    ],
    _postman_variable_scope: "environment",
    _postman_exported_using: "lucky-cloud/scripts/export-api-postman.mjs",
  };
}

function buildMarkdown(rows) {
  const grouped = new Map();
  for (const row of rows) {
    if (!grouped.has(row.module)) grouped.set(row.module, []);
    grouped.get(row.module).push(row);
  }
  const lines = [
    "# Lucky Cloud IM API Export",
    "",
    "Generated from backend Controller annotations. Import `lucky-cloud-im-postman-collection.json` into Postman or Apipost, then import `lucky-cloud-local.postman_environment.json` as the environment.",
    "",
    "| Module | Count |",
    "| --- | ---: |",
  ];
  for (const [module, items] of grouped.entries()) {
    lines.push(`| ${module} | ${items.length} |`);
  }
  lines.push("", "## Endpoints", "");
  for (const [module, items] of grouped.entries()) {
    lines.push(`### ${module}`, "", "| Method | Path | Controller | Summary |", "| --- | --- | --- | --- |");
    for (const item of items) {
      lines.push(`| ${item.method} | \`/${modules.find((m) => m.name === module).gatewayPrefix}${item.path}\` | ${item.controller} | ${item.summary ?? item.methodName} |`);
    }
    lines.push("");
  }
  return `${lines.join("\n")}\n`;
}

mkdirSync(outDir, { recursive: true });
const { collection, rows } = buildCollection();
writeFileSync(path.join(outDir, "lucky-cloud-im-postman-collection.json"), `${JSON.stringify(collection, null, 2)}\n`);
writeFileSync(path.join(outDir, "lucky-cloud-local.postman_environment.json"), `${JSON.stringify(buildEnvironment(), null, 2)}\n`);
writeFileSync(path.join(outDir, "lucky-cloud-im-api-list.md"), buildMarkdown(rows));
console.log(`Exported ${rows.length} endpoints to ${path.relative(root, outDir)}`);
