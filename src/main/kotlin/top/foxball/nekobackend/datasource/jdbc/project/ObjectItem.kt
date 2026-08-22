package top.foxball.nekobackend.datasource.jdbc.project

import jakarta.persistence.*
import org.hibernate.annotations.BatchSize

/** 项目条目实体，保存项目展示、招募、联系方式和管理凭证等信息。 */
@Entity
@Table(
    name = "object_item",
    indexes = [
        Index(name = "idx_object_item_status", columnList = "status"),
        Index(name = "idx_object_item_type", columnList = "type"),
        Index(name = "idx_object_item_leader_mc_id", columnList = "leader_mc_id"),
    ],
)
class ObjectItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    var id: Int? = null

    /** 项目标题，用于列表和详情页展示。 */
    @Column(name = "title", nullable = false, length = 128)
    var title: String? = null

    /** 项目类型，例如建筑、生存、红石、插件或其他自定义分类。 */
    @Column(name = "type", nullable = false, length = 64)
    var type: String? = null

    /** 项目简介，用于列表页展示的短文本。 */
    @Column(name = "introduction", length = 255)
    var introduction: String? = null

    /** 项目详细说明。 */
    @Lob
    @Column(name = "description")
    var description: String? = null

    /** 项目状态，使用字符串形式保存枚举名称。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    var status: ObjectItemStatus? = ObjectItemStatus.PENDING

    /** 项目负责人展示名称。 */
    @Column(name = "leader", length = 64)
    var leader: String? = null

    /** 项目需要招募的成员需求列表。 */
    @ElementCollection(fetch = FetchType.EAGER)
    @BatchSize(size = 50)
    @CollectionTable(
        name = "object_item_need_members",
        joinColumns = [JoinColumn(name = "object_item_id", referencedColumnName = "id")],
    )
    var needMembers: MutableList<NeedMemberItem>? = null

    /** 项目标签列表，用于检索和前端筛选。 */
    @ElementCollection(fetch = FetchType.EAGER)
    @BatchSize(size = 50)
    @CollectionTable(
        name = "object_item_tag",
        joinColumns = [JoinColumn(name = "object_item_id", referencedColumnName = "id")],
    )
    @Column(name = "tag", length = 32)
    var tags: MutableList<String>? = null

    /** 负责人 Minecraft ID。 */
    @Column(name = "leader_mc_id", length = 64)
    var leaderMcId: String? = null

    /** 联系方式。 */
    @Column(name = "contact_information", length = 255)
    var contactInformation: String? = null

    /** Project cover image URL. */
    @Column(name = "cover_image_url", length = 1024)
    var coverImageUrl: String? = null

    /** Project completion percentage, constrained by the service layer to 0..100. */
    @Column(name = "progress")
    var progress: Int? = 0

    /** 项目控制密码或管理凭证，应保存加密或散列后的值。 */
    @Column(name = "control_password", length = 255)
    var controlPassword: String? = null
}

/** 项目招募成员需求。 */
@Embeddable
class NeedMemberItem {
    /** 所需技能或岗位。 */
    @Column(name = "skill", length = 64)
    var skill: String? = null

    /** 需要的人数。 */
    @Column(name = "number")
    var number: Long? = null

    /** 需求说明。 */
    @Column(name = "context", length = 255)
    var context: String? = null
}

/** 项目条目状态。 */
enum class ObjectItemStatus {
    /** 待审核。 */
    PENDING,

    /** 审核通过。 */
    APPROVED,

    /** 审核未通过。 */
    REJECTED,

    /** 已删除。 */
    DELETED,

    /** 筹备中。 */
    PREPARING,

    /** 招募中。 */
    RECRUITING,

    /** 制作中。 */
    IN_PROGRESS,

    /** 暂缓。 */
    PAUSED,
}
