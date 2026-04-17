package lms.ika.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("document")
public class Document implements Serializable {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String title;
    private String content;
    private String type; // pdf, markdown, txt等
    private String path; // 文档存储路径
    private String vectorId; // 向量ID
    private Long userId; // 上传用户ID
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Integer status; // 0: 未处理, 1: 已处理, 2: 处理失败
}