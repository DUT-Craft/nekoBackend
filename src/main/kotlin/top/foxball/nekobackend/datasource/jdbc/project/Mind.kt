package top.foxball.nekobackend.datasource.jdbc.project

import jakarta.persistence.*
import java.time.LocalDateTime

/** 想法实体，保存用户提交的项目灵感、建议或想法内容。 */
@Entity
@Table(
    name = "mind",
    indexes = [
        Index(name = "idx_mind_status", columnList = "status"),
        Index(name = "idx_mind_mc_id", columnList = "mc_id"),
        Index(name = "idx_mind_title", columnList = "title"),
    ],
)
class Mind {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    var id: Int? = null

    /** 想法标题，用于列表和详情页展示。 */
    @Column(name = "title", nullable = false, length = 128)
    var title: String? = null

    /** 提交者昵称。 */
    @Column(name = "nick_name", length = 64)
    var nickName: String? = null

    /** 想法状态，使用字符串形式保存枚举名称。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    var status: MindStatus? = MindStatus.PENDING

    /** 想法正文内容。 */
    @Lob
    @Column(name = "content")
    var content: String? = null

    /** 提交者 Minecraft ID。 */
    @Column(name = "mc_id", length = 64)
    var mcId: String? = null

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

/** 想法状态。 */
enum class MindStatus {
    /** 待审核。 */
    PENDING,

    /** 审核通过。 */
    APPROVED,

    /** 审核未通过。 */
    REJECTED,

    /** 已删除。 */
    DELETED,
}
