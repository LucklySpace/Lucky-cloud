package com.xy.lucky.mybatis.autoconfigure;

import com.baomidou.mybatisplus.annotation.DbType;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** MyBatis-Plus 公共插件配置，不包含任何领域审计字段语义。 */
@ConfigurationProperties("lucky.mybatis")
public class LuckyMybatisProperties {

    private boolean paginationEnabled = true;
    private DbType databaseType = DbType.POSTGRE_SQL;
    private long maxPageSize = 500;
    private boolean optimisticLockEnabled = true;

    public boolean isPaginationEnabled() {
        return paginationEnabled;
    }

    public void setPaginationEnabled(boolean paginationEnabled) {
        this.paginationEnabled = paginationEnabled;
    }

    public DbType getDatabaseType() {
        return databaseType;
    }

    public void setDatabaseType(DbType databaseType) {
        this.databaseType = databaseType;
    }

    public long getMaxPageSize() {
        return maxPageSize;
    }

    public void setMaxPageSize(long maxPageSize) {
        if (maxPageSize < 1) {
            throw new IllegalArgumentException("lucky.mybatis.max-page-size must be greater than zero");
        }
        this.maxPageSize = maxPageSize;
    }

    public boolean isOptimisticLockEnabled() {
        return optimisticLockEnabled;
    }

    public void setOptimisticLockEnabled(boolean optimisticLockEnabled) {
        this.optimisticLockEnabled = optimisticLockEnabled;
    }
}
