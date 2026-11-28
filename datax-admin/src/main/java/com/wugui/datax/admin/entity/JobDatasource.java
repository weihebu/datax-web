package com.wugui.datax.admin.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.wugui.datax.admin.core.handler.AESEncryptHandler;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;
import java.util.Date;

/**
 * jdbc数据源配置实体类(job_jdbc_datasource)
 *
 * @author zhouhongfa@gz-yibo.com
 * @version v1.0
 * @since 2019-07-30
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Schema(description = "jdbc数据源配置实体")
@TableName("job_jdbc_datasource")
public class JobDatasource extends Model<JobDatasource> {

    @TableId(value = "id", type = IdType.AUTO)
    @Schema(description = "自增主键")
    private Long id;

    @Schema(description = "数据源名称")
    private String datasourceName;

    @Schema(description = "数据源")
    private String datasource;

    @Schema(description = "数据源分组")
    private String datasourceGroup;

    @Schema(description = "用户名")
    @TableField(typeHandler = AESEncryptHandler.class)
    private String jdbcUsername;

    @TableField(typeHandler = AESEncryptHandler.class)
    @Schema(description = "密码")
    private String jdbcPassword;

    @Schema(description = "jdbc url")
    private String jdbcUrl;

    @Schema(description = "jdbc驱动类")
    private String jdbcDriverClass;

    @TableLogic
    @Schema(description = "状态：0删除 1启用 2禁用")
    private Integer status;

    @TableField(fill = FieldFill.INSERT)
    @Schema(description = "创建人", hidden = true)
    private String createBy;

    @TableField(fill = FieldFill.INSERT)
    @JsonFormat(pattern = "yyyy/MM/dd", timezone = "GMT+8")
    @Schema(description = "创建时间", hidden = true)
    private Date createDate;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    @Schema(description = "更新人", hidden = true)
    private String updateBy;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    @JsonFormat(pattern = "yyyy/MM/dd", timezone = "GMT+8")
    @Schema(description = "更新时间", hidden = true)
    private Date updateDate;

    @Schema(description = "备注", hidden = true)
    private String comments;

    @Schema(description = "zookeeper地址", hidden = true)
    private String zkAdress;

    @Schema(description = "数据库名", hidden = true)
    private String databaseName;

    @Override
    public Serializable pkVal() {
        return this.id;
    }
}