#!/bin/bash
# 主库入口：把 deploy/sql 顶层脚本拷进镜像内可写的 initdb 目录，再追加集群复制初始化脚本。
# （不能直接在只读目录挂载内再挂单文件——Docker Desktop 无法在 ro 挂载内创建挂载点。）
# initdb 只在数据卷为空时执行一次，重复启动时这里的拷贝无副作用。
set -euo pipefail

if [ -d /sql-src ]; then
    cp -L /sql-src/*.sql /docker-entrypoint-initdb.d/
    cp /cluster-init/zz-replication-init.sh /docker-entrypoint-initdb.d/
    chmod +r /docker-entrypoint-initdb.d/*
fi

exec docker-entrypoint.sh postgres
