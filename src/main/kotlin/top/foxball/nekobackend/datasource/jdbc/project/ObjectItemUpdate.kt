package top.foxball.nekobackend.datasource.jdbc.project

import jakarta.persistence.*
import java.time.LocalDateTime

/** 项目动态实体，记录某个项目条目下的更新日志或进展公告。 */
@Entity
@Table(
    name = "object_item_update",
    indexes = [
        Index(name = "idx_object_item_update_item_id", columnList = "object_item_id"),
        Index(name = "idx_object_item_update_status", columnList = "status"),
    ],
)
class ObjectItemUpdate {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    var id: Int? = null

    /** 所属项目条目 ID。 */
    @Column(name = "object_item_id", nullable = false)
    var objectItemId: Int? = null

    /** 动态标题。 */
    @Column(name = "title", nullable = false, length = 128)
    var title: String? = null

    /** 动态正文。 */
    @Lob
    @Column(name = "content")
    var content: String? = null

    /** 附图 URL，可空。 */
    @Column(name = "image_url", length = 512)
    var imageUrl: String? = null

    /** 动态状态，使用字符串形式保存枚举名称。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    var status: ObjectItemUpdateStatus? = ObjectItemUpdateStatus.PENDING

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

/** 项目动态状态。 */
enum class ObjectItemUpdateStatus {
    /** 待审核。 */
    PENDING,

    /** 审核通过。 */
    APPROVED,

    /** 审核未通过。 */
    REJECTED,

    /** 已删除。 */
    DELETED,
}
