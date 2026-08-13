-- Release API 的标准客户端标识。脚本可重复执行，不覆盖后台已经维护的应用资料。
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
INSERT INTO "public"."im_app" ("app_code", "app_name", "app_type", "bundle_id", "description")
SELECT 'lucky-desktop', 'Lucky Desktop', 'desktop', 'com.xy.im', 'Lucky Tauri desktop client'
WHERE NOT EXISTS (
    SELECT 1 FROM "public"."im_app" WHERE "app_code" = 'lucky-desktop' AND "deleted" = false
);

INSERT INTO "public"."im_app" ("app_code", "app_name", "app_type", "bundle_id", "description")
SELECT 'lucky-mobile', 'Lucky Mobile', 'mobile', 'com.xy.mobile', 'Lucky Flutter mobile client'
WHERE NOT EXISTS (
    SELECT 1 FROM "public"."im_app" WHERE "app_code" = 'lucky-mobile' AND "deleted" = false
);
