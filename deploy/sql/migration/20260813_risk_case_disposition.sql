-- im-risk 举报案件「结案即处置」闭环增量迁移；目标库 im-core；幂等可重复执行。
-- 结案违规成立时可一体化下发处罚，并把处罚回链到来源举报案件。
BEGIN;

-- 处罚回链来源举报案件：串起 举报 → 审核 → 处置 闭环；引擎主动处罚该列为空。
ALTER TABLE "public"."im_risk_punishment"
    ADD COLUMN IF NOT EXISTS "case_id" int8;

COMMENT ON COLUMN "public"."im_risk_punishment"."case_id"
    IS '来源举报案件ID：结案即处置写入，串起举报→审核→处置闭环；引擎主动处罚为空';

CREATE INDEX IF NOT EXISTS "idx_im_risk_punishment_case"
    ON "public"."im_risk_punishment" ("case_id") WHERE "case_id" IS NOT NULL;

COMMIT;
