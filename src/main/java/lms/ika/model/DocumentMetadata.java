package lms.ika.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("document_metadata")
public class DocumentMetadata implements Serializable {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long documentId;
    private String docType;
    private String subject;
    private String title;
    private Integer recordCount;
    private String keywords;
    private String summary;
    private String extraInfo;
    private LocalDateTime createTime;
}
