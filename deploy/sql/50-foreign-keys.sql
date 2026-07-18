-- ============================================================
-- Lucky Cloud · 外键约束（所有表创建后统一施加，消除跨域文件的建表顺序依赖）
-- ============================================================
-- ----------------------------
-- Foreign Keys structure for table im_auth_token
-- ----------------------------
ALTER TABLE "public"."im_auth_token" ADD CONSTRAINT "fk_im_auth_token_device" FOREIGN KEY ("device_id") REFERENCES "public"."im_user_device" ("device_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_auth_token" ADD CONSTRAINT "fk_im_auth_token_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_chat
-- ----------------------------
ALTER TABLE "public"."im_chat" ADD CONSTRAINT "fk_im_chat_session" FOREIGN KEY ("session_id") REFERENCES "public"."im_session" ("session_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_chat" ADD CONSTRAINT "fk_im_chat_user" FOREIGN KEY ("owner_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_friend_apply
-- ----------------------------
ALTER TABLE "public"."im_friend_apply" ADD CONSTRAINT "fk_im_friend_apply_handle" FOREIGN KEY ("handle_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_friend_apply" ADD CONSTRAINT "fk_im_friend_apply_target" FOREIGN KEY ("target_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_friend_apply" ADD CONSTRAINT "fk_im_friend_apply_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_friend_blacklist
-- ----------------------------
ALTER TABLE "public"."im_friend_blacklist" ADD CONSTRAINT "fk_im_friend_blacklist_target" FOREIGN KEY ("target_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_friend_blacklist" ADD CONSTRAINT "fk_im_friend_blacklist_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_friend_relation
-- ----------------------------
ALTER TABLE "public"."im_friend_relation" ADD CONSTRAINT "fk_im_friend_relation_friend" FOREIGN KEY ("friend_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_friend_relation" ADD CONSTRAINT "fk_im_friend_relation_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_friend_relation_ext
-- ----------------------------
ALTER TABLE "public"."im_friend_relation_ext" ADD CONSTRAINT "fk_im_friend_relation_ext_friend" FOREIGN KEY ("friend_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_friend_relation_ext" ADD CONSTRAINT "fk_im_friend_relation_ext_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_group_apply
-- ----------------------------
ALTER TABLE "public"."im_group_apply" ADD CONSTRAINT "fk_im_group_apply_group" FOREIGN KEY ("group_id") REFERENCES "public"."im_group_base" ("group_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_apply" ADD CONSTRAINT "fk_im_group_apply_operator" FOREIGN KEY ("operator_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_apply" ADD CONSTRAINT "fk_im_group_apply_user" FOREIGN KEY ("apply_user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_group_base
-- ----------------------------
ALTER TABLE "public"."im_group_base" ADD CONSTRAINT "fk_im_group_base_owner" FOREIGN KEY ("owner_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_group_ext
-- ----------------------------
ALTER TABLE "public"."im_group_ext" ADD CONSTRAINT "fk_im_group_ext_group" FOREIGN KEY ("group_id") REFERENCES "public"."im_group_base" ("group_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_group_forbid
-- ----------------------------
ALTER TABLE "public"."im_group_forbid" ADD CONSTRAINT "fk_im_group_forbid_group" FOREIGN KEY ("group_id") REFERENCES "public"."im_group_base" ("group_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_forbid" ADD CONSTRAINT "fk_im_group_forbid_lifter" FOREIGN KEY ("lift_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_forbid" ADD CONSTRAINT "fk_im_group_forbid_operator" FOREIGN KEY ("forbid_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_group_member
-- ----------------------------
ALTER TABLE "public"."im_group_member" ADD CONSTRAINT "fk_im_group_member_group" FOREIGN KEY ("group_id") REFERENCES "public"."im_group_base" ("group_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_member" ADD CONSTRAINT "fk_im_group_member_inviter" FOREIGN KEY ("inviter_user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_member" ADD CONSTRAINT "fk_im_group_member_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_group_member_log
-- ----------------------------
ALTER TABLE "public"."im_group_member_log" ADD CONSTRAINT "fk_im_group_member_log_group" FOREIGN KEY ("group_id") REFERENCES "public"."im_group_base" ("group_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_member_log" ADD CONSTRAINT "fk_im_group_member_log_operator" FOREIGN KEY ("operator_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_member_log" ADD CONSTRAINT "fk_im_group_member_log_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_group_member_policy
-- ----------------------------
ALTER TABLE "public"."im_group_member_policy" ADD CONSTRAINT "fk_im_group_member_policy_group" FOREIGN KEY ("group_id") REFERENCES "public"."im_group_base" ("group_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_member_policy" ADD CONSTRAINT "fk_im_group_member_policy_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_group_notice
-- ----------------------------
ALTER TABLE "public"."im_group_notice" ADD CONSTRAINT "fk_im_group_notice_group" FOREIGN KEY ("group_id") REFERENCES "public"."im_group_base" ("group_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_notice" ADD CONSTRAINT "fk_im_group_notice_publisher" FOREIGN KEY ("publisher_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_message_delivery
-- ----------------------------
ALTER TABLE "public"."im_message_delivery" ADD CONSTRAINT "fk_im_message_delivery_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_offline_message
-- ----------------------------
ALTER TABLE "public"."im_offline_message" ADD CONSTRAINT "fk_im_offline_message_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_private_message
-- ----------------------------
ALTER TABLE "public"."im_private_message" ADD CONSTRAINT "fk_im_private_message_from_user" FOREIGN KEY ("from_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_private_message" ADD CONSTRAINT "fk_im_private_message_to_user" FOREIGN KEY ("to_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_private_message" ADD CONSTRAINT "fk_im_private_message_session" FOREIGN KEY ("session_id") REFERENCES "public"."im_session" ("session_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_group_message
-- ----------------------------
ALTER TABLE "public"."im_group_message" ADD CONSTRAINT "fk_im_group_message_from_user" FOREIGN KEY ("from_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_message" ADD CONSTRAINT "fk_im_group_message_group" FOREIGN KEY ("group_id") REFERENCES "public"."im_group_base" ("group_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_message" ADD CONSTRAINT "fk_im_group_message_session" FOREIGN KEY ("session_id") REFERENCES "public"."im_session" ("session_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_session
-- ----------------------------
ALTER TABLE "public"."im_session" ADD CONSTRAINT "fk_im_session_group" FOREIGN KEY ("group_id") REFERENCES "public"."im_group_base" ("group_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_session" ADD CONSTRAINT "fk_im_session_user_a" FOREIGN KEY ("user_a_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_session" ADD CONSTRAINT "fk_im_session_user_b" FOREIGN KEY ("user_b_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_session_read_cursor
-- ----------------------------
ALTER TABLE "public"."im_session_read_cursor" ADD CONSTRAINT "fk_im_session_read_cursor_session" FOREIGN KEY ("session_id") REFERENCES "public"."im_session" ("session_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_session_read_cursor" ADD CONSTRAINT "fk_im_session_read_cursor_user" FOREIGN KEY ("owner_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_sticker
-- ----------------------------
ALTER TABLE "public"."im_sticker" ADD CONSTRAINT "fk_im_sticker_pack" FOREIGN KEY ("pack_id") REFERENCES "public"."im_sticker_pack" ("id") ON DELETE CASCADE ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_system_notice_user
-- ----------------------------
ALTER TABLE "public"."im_system_notice_user" ADD CONSTRAINT "fk_im_system_notice_user_notice" FOREIGN KEY ("notice_id") REFERENCES "public"."im_system_notice" ("notice_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_system_notice_user" ADD CONSTRAINT "fk_im_system_notice_user_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_user_data
-- ----------------------------
ALTER TABLE "public"."im_user_data" ADD CONSTRAINT "fk_im_user_data_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_user_device
-- ----------------------------
ALTER TABLE "public"."im_user_device" ADD CONSTRAINT "fk_im_user_device_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_enum_dict_item
-- ----------------------------
ALTER TABLE "public"."im_enum_dict_item" ADD CONSTRAINT "fk_im_enum_dict_item_dict" FOREIGN KEY ("dict_id") REFERENCES "public"."im_enum_dict" ("dict_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_sensitive_word
-- ----------------------------
ALTER TABLE "public"."im_sensitive_word" ADD CONSTRAINT "fk_im_sensitive_word_type" FOREIGN KEY ("type_id") REFERENCES "public"."im_sensitive_word_type" ("id") ON DELETE NO ACTION ON UPDATE NO ACTION;
