-- ============================================================
-- Lucky Cloud · 公共函数（update_time 自动维护触发器函数；必须先于建表/触发器执行）
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- ============================================================
-- ----------------------------
-- Function structure for fn_im_set_update_time
-- ----------------------------
DROP FUNCTION IF EXISTS "public"."fn_im_set_update_time"();
CREATE FUNCTION "public"."fn_im_set_update_time"()
    RETURNS "pg_catalog"."trigger" AS $BODY$
BEGIN
    NEW.update_time := CURRENT_TIMESTAMP(3);
RETURN NEW;
END;
$BODY$
LANGUAGE plpgsql VOLATILE
  COST 100;

COMMENT ON FUNCTION "public"."fn_im_set_update_time"() IS '统一维护 update_time（更新时间）触发器函数（单位：毫秒）';
