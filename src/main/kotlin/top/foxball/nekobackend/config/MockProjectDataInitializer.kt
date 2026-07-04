package top.foxball.nekobackend.config

import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.stereotype.Component
import top.foxball.nekobackend.datasource.jdbc.project.Mind
import top.foxball.nekobackend.datasource.jdbc.project.MindRepository
import top.foxball.nekobackend.datasource.jdbc.project.MindStatus
import top.foxball.nekobackend.datasource.jdbc.project.NeedMemberItem
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItem
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemRepository
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemStatus

/**
 * 应用启动后自动生成项目（ObjectItem）与想法（Mind）模拟数据。
 *
 * 样例覆盖全部状态枚举与常见字段组合（含/缺昵称、联系方式、招募需求、标签等）。
 * 仅在尚不存在带 [MOCK_PREFIX] 标记的模拟记录时写入，确保重复启动不会产生重复数据。
 */
@Component
class MockProjectDataInitializer(
    private val mindRepository: MindRepository,
    private val objectItemRepository: ObjectItemRepository,
) : ApplicationRunner {

    override fun run(args: ApplicationArguments) {
        seedMinds()
        seedObjectItems()
    }

    private fun seedMinds() {
        val hasMockData = mindRepository.findAll()
            .any { (it.title ?: "").startsWith(MOCK_PREFIX) }
        if (hasMockData) {
            return
        }

        val minds = listOf(
            buildMind(
                title = "【模拟】希望新增主城跨服传送菜单",
                nickName = "模拟玩家·小喵",
                status = MindStatus.APPROVED,
                content = """
                    建议在主城中心增设一个可视化的跨服传送菜单：
                    1. 使用 NPC 或告示牌触发，降低新手上手成本；
                    2. 菜单按生存、小游戏、建筑服分类展示；
                    3. 支持显示各子服在线人数，方便玩家选择。
                """.trimIndent(),
                mcId = "neko_mock_01",
            ),
            buildMind(
                title = "【模拟】关于每周生存活动的玩法建议",
                nickName = "模拟玩家·阿橘",
                status = MindStatus.APPROVED,
                content = "可以每周六晚举办一次生存 scavenger hunt（寻宝）活动，由系统随机生成目标物品清单，最先集齐的队伍获得限定称号与积分奖励，既能活跃气氛也能促进玩家协作。",
                mcId = "neko_mock_02",
            ),
            buildMind(
                title = "【模拟】申请增加一个建筑作品展示区",
                nickName = "模拟玩家·青苔石",
                status = MindStatus.PENDING,
                content = "希望能在主城附近开辟一块建筑展示区，定期收录玩家优秀作品并配上作者署名牌，方便新人参观学习，也能给建筑党更多展示机会。",
            ),
            buildMind(
                title = "【模拟】插件想法：自动整理箱子",
                status = MindStatus.PENDING,
                content = "构思了一个插件：玩家 shift+右键箱子时可按物品 ID 自动排序整理，并可设置白名单槽位锁定，避免误覆盖。希望能由插件组评估可行性。",
                mcId = "neko_mock_03",
            ),
            buildMind(
                title = "【模拟】建议把出生点改到天上",
                nickName = "模拟玩家·云朵",
                status = MindStatus.REJECTED,
                content = "如题，感觉空中出生点更帅气。",
                mcId = "neko_mock_04",
            ),
            buildMind(
                title = "【模拟】再来一个红石教程区",
                nickName = "模拟玩家·电流",
                status = MindStatus.REJECTED,
                content = "与既有红石入门展区重复，暂不重复建设。",
                mcId = "neko_mock_05",
            ),
            buildMind(
                title = "【模拟】曾经提过的礼包想法（已撤回）",
                nickName = "模拟玩家·回忆",
                status = MindStatus.DELETED,
                content = "新玩家上线礼包的想法，作者已自行撤回。",
                mcId = "neko_mock_06",
            ),
            buildMind(
                title = "【模拟】短想法样例",
                nickName = "路人甲",
                status = MindStatus.APPROVED,
                content = "希望夜晚的怪物刷新少一点。",
            ),
        )

        mindRepository.saveAll(minds)
        println("已生成模拟想法数据：${minds.size} 条")
    }

    private fun seedObjectItems() {
        val hasMockData = objectItemRepository.findAll()
            .any { (it.title ?: "").startsWith(MOCK_PREFIX) }
        if (hasMockData) {
            return
        }

        val items = listOf(
            buildObjectItem(
                title = "【模拟】主城中央喷泉广场重建工程",
                type = "建筑",
                introduction = "对主城核心广场进行整体翻新，新增喷泉、休憩区与导引牌。",
                description = """
                    项目目标：将原有空地改造为兼具美观与功能性的中央广场。
                    - 主体：圆形喷泉 + 灯柱环廊；
                    - 周边：四个方向设置传送门与商店入口；
                    - 工期：预计三周，分阶段提交截图验收。
                """.trimIndent(),
                status = ObjectItemStatus.IN_PROGRESS,
                leader = "模拟建筑组·白石",
                needMembers = listOf(
                    buildNeedMember("建筑师", 3, "具备大型建筑经验，熟悉中式/欧式风格"),
                    buildNeedMember("地形师", 1, "负责周边地形与植被点缀"),
                    buildNeedMember("内饰师", 2, "负责广场周边建筑内部装修"),
                ),
                tags = listOf("主城", "长期", "合作", "审核中"),
                leaderMcId = "neko_mock_build_01",
                contactInformation = "QQ群：100000001",
                controlPassword = "mock-pwd-build-01",
            ),
            buildObjectItem(
                title = "【模拟】全自动刷怪塔设计项目",
                type = "红石",
                introduction = "设计并搭建适用于生存服的高效率刷怪塔。",
                description = "目标产出：基于版本 1.20 的实体压缩与刷怪机制，搭建每小时产线效率可观的刷怪塔，附上原理图与建造教程。",
                status = ObjectItemStatus.IN_PROGRESS,
                leader = "模拟红石组·电流",
                needMembers = listOf(
                    buildNeedMember("红石工程师", 2, "精通实体处理与时序控制"),
                    buildNeedMember("测试员", 1, "负责效率与稳定性测试"),
                ),
                tags = listOf("生存", "红石", "教程"),
                leaderMcId = "neko_mock_redstone_01",
                contactInformation = "游戏内邮件：电流",
            ),
            buildObjectItem(
                title = "【模拟】新区生存地图搭建",
                type = "生存",
                introduction = "为下一次赛季准备全新生存地图。",
                description = "暂缓原因：等待版本更新后再启动，避免重复返工。",
                status = ObjectItemStatus.PAUSED,
                leader = "模拟生存组·旅人",
                needMembers = listOf(
                    buildNeedMember("地形规划", 2),
                ),
                tags = listOf("生存", "赛季"),
                leaderMcId = "neko_mock_survival_01",
            ),
            buildObjectItem(
                title = "【模拟】背包分类整理插件开发",
                type = "插件",
                introduction = "实现一键整理、槽位锁定与白名单功能。",
                description = "功能点见对应想法条目，待审核通过后正式立项。",
                status = ObjectItemStatus.PENDING,
                leader = "模拟插件组·源码",
                needMembers = listOf(
                    buildNeedMember("Java 开发", 1, "熟悉 Bukkit/Spigot API"),
                ),
                tags = listOf("插件", "待审核"),
                leaderMcId = "neko_mock_plugin_01",
                contactInformation = "QQ：100000002",
            ),
            buildObjectItem(
                title = "【模拟】万圣节限时活动策划",
                type = "活动",
                status = ObjectItemStatus.PENDING,
                leader = "模拟活动组·南瓜",
                tags = listOf("活动", "节日"),
            ),
            buildObjectItem(
                title = "【模拟】自定义生物 Mod 立项",
                type = "周边",
                introduction = "尝试制作服务器专属生物 Mod。",
                description = "未通过原因：维护成本较高且与服务器定位不符，暂不立项。",
                status = ObjectItemStatus.REJECTED,
                leader = "模拟周边组·零件",
                tags = listOf("mod", "已驳回"),
                leaderMcId = "neko_mock_mod_01",
            ),
            buildObjectItem(
                title = "【模拟】废弃的旧商店街改造（已归档）",
                type = "建筑",
                description = "项目已归档删除，保留记录备查。",
                status = ObjectItemStatus.DELETED,
                leader = "模拟建筑组·旧档",
                tags = listOf("已归档"),
            ),
            buildObjectItem(
                title = "【模拟】跑酷地图制作",
                type = "地图",
                introduction = "制作三关递进难度的跑酷挑战地图。",
                description = "由个人独立完成，无需招募成员。",
                status = ObjectItemStatus.IN_PROGRESS,
                leader = "模拟地图组·飞腿",
                tags = listOf("跑酷", "单人"),
                leaderMcId = "neko_mock_parkour_01",
                contactInformation = "Discord：parkour#0001",
            ),
        )

        objectItemRepository.saveAll(items)
        println("已生成模拟项目数据：${items.size} 条")
    }

    private fun buildMind(
        title: String,
        nickName: String? = null,
        status: MindStatus = MindStatus.PENDING,
        content: String? = null,
        mcId: String? = null,
    ): Mind = Mind().also {
        it.title = title
        it.nickName = nickName
        it.status = status
        it.content = content
        it.mcId = mcId
    }

    private fun buildObjectItem(
        title: String,
        type: String,
        introduction: String? = null,
        description: String? = null,
        status: ObjectItemStatus = ObjectItemStatus.PENDING,
        leader: String? = null,
        needMembers: List<NeedMemberItem> = emptyList(),
        tags: List<String> = emptyList(),
        leaderMcId: String? = null,
        contactInformation: String? = null,
        controlPassword: String? = null,
    ): ObjectItem = ObjectItem().also {
        it.title = title
        it.type = type
        it.introduction = introduction
        it.description = description
        it.status = status
        it.leader = leader
        it.needMembers = needMembers.toMutableList()
        it.tags = tags.toMutableList()
        it.leaderMcId = leaderMcId
        it.contactInformation = contactInformation
        it.controlPassword = controlPassword
    }

    private fun buildNeedMember(skill: String, number: Long, context: String? = null): NeedMemberItem =
        NeedMemberItem().also {
            it.skill = skill
            it.number = number
            it.context = context
        }

    private companion object {
        /** 模拟记录的标题前缀，用于幂等去重。 */
        private const val MOCK_PREFIX = "【模拟】"
    }
}
