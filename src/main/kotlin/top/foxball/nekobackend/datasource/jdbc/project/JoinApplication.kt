package top.foxball.nekobackend.datasource.jdbc.project

import jakarta.persistence.*
import java.time.LocalDateTime

/** 加入申请实体，保存玩家希望加入某个项目条目的申请信息。 */
@Entity
@Table(
    name = "join_application",
    indexes = [
        Index(name = "idx_join_application_item_id", columnList = "object_item_id"),
        Index(name = "idx_join_application_status", columnList = "status"),
    ],
)
class JoinApplication {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    var id: Int? = null

    /** 目标项目条目 ID。 */
    @Column(name = "object_item_id", nullable = false)
    var objectItemId: Int? = null

    /** 申请人昵称。 */
    @Column(name = "nick_name", nullable = false, length = 64)
    var nickName: String? = null

    /** 申请人 Minecraft ID。 */
    @Column(name = "mc_id", nullable = false, length = 64)
    var mcId: String? = null

    /** 申请人联系方式。 */
    @Column(name = "contact", nullable = false, length = 255)
    var contact: String? = null

    /** 申请理由。 */
    @Lob
    @Column(name = "reason", nullable = false)
    var reason: String? = null

    /** 申请的岗位，对应项目招工需求 needMembers[].skill，可空。 */
    @Column(name = "skill", length = 64)
    var skill: String? = null

    /** 申请状态，使用字符串形式保存枚举名称。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    var status: JoinApplicationStatus? = JoinApplicationStatus.PENDING

    /** 拒绝理由，项目方 / 管理员拒绝申请时填写，仅 REJECTED 状态下有值，便于反馈给申请人。 */
    @Column(name = "reject_reason", length = 255)
    var rejectReason: String? = null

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

/** 加入申请状态。 */
enum class JoinApplicationStatus {
    /** 待处理。 */
    PENDING,

    /** 已联系。 */
    CONTACTED,

    /** 已通过。 */
    ACCEPTED,

    /** 已拒绝。 */
    REJECTED,
}
