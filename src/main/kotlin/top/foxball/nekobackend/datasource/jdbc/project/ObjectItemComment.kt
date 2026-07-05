package top.foxball.nekobackend.datasource.jdbc.project

import jakarta.persistence.*
import java.time.LocalDateTime

/** 项目评论实体，保存玩家对某个项目条目公开发表的评论。 */
@Entity
@Table(
    name = "object_item_comment",
    indexes = [
        Index(name = "idx_object_item_comment_item_id", columnList = "object_item_id"),
        Index(name = "idx_object_item_comment_status", columnList = "status"),
    ],
)
class ObjectItemComment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    var id: Int? = null

    /** 所属项目条目 ID。 */
    @Column(name = "object_item_id", nullable = false)
    var objectItemId: Int? = null

    /** 评论者昵称。 */
    @Column(name = "nick_name", length = 64)
    var nickName: String? = null

    /** 评论内容。 */
    @Lob
    @Column(name = "content", nullable = false)
    var content: String? = null

    /** 评论状态，使用字符串形式保存枚举名称。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    var status: ObjectItemCommentStatus? = ObjectItemCommentStatus.PENDING

    /** 创建时间。 */
    @Column(name = "create_time", nullable = false)
    var createTime: LocalDateTime? = null

    /** 更新时间。 */
    @Column(name = "update_time", nullable = false)
    var updateTime: LocalDateTime? = null

    @PrePersist
    fun prePersist() {
        val now = LocalDateTime.now()
        createTime = createTime ?: now
        updateTime = updateTime ?: now
    }

    @PreUpdate
    fun preUpdate() {
        updateTime = LocalDateTime.now()
    }
}

/** 项目评论状态。 */
enum class ObjectItemCommentStatus {
    /** 待审核。 */
    PENDING,

    /** 审核通过。 */
    APPROVED,

    /** 审核未通过。 */
    REJECTED,

    /** 已删除。 */
    DELETED,
}
