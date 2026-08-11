package top.foxball.nekobackend.config

import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
import top.foxball.nekobackend.datasource.jdbc.project.JoinApplication
import top.foxball.nekobackend.datasource.jdbc.project.JoinApplicationRepository
import top.foxball.nekobackend.datasource.jdbc.project.JoinApplicationStatus
import top.foxball.nekobackend.datasource.jdbc.project.Mind
import top.foxball.nekobackend.datasource.jdbc.project.MindRepository
import top.foxball.nekobackend.datasource.jdbc.project.MindStatus
import top.foxball.nekobackend.datasource.jdbc.project.NeedMemberItem
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItem
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemComment
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemCommentRepository
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemCommentStatus
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemRepository
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemStatus
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemUpdate
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemUpdateRepository
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemUpdateStatus
import java.time.LocalDateTime

/**
 * 应用启动后自动生成项目（ObjectItem）与想法（Mind）模拟数据。
 *
 * 样例覆盖全部状态枚举与常见字段组合（含/缺昵称、联系方式、招募需求、标签等）。
 * 仅在尚不存在带 [MOCK_PREFIX] 标记的模拟记录时写入，确保重复启动不会产生重复数据。
 */
@Component
@ConditionalOnProperty(prefix = "neko.demo-data", name = ["enabled"], havingValue = "true")
class MockProjectDataInitializer(
    private val mindRepository: MindRepository,
    private val objectItemRepository: ObjectItemRepository,
    private val objectItemUpdateRepository: ObjectItemUpdateRepository,
    private val objectItemCommentRepository: ObjectItemCommentRepository,
    private val joinApplicationRepository: JoinApplicationRepository,
) : ApplicationRunner {

    override fun run(args: ApplicationArguments) {
        seedMinds()
        val items = seedObjectItems()
        seedUpdates(items)
        seedComments(items)
        seedApplications(items)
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
            buildMind(
                title = "【模拟】关于经济系统通胀的应对建议",
                nickName = "模拟玩家·财迷",
                status = MindStatus.APPROVED,
                content = """
                    近期服务器物价持续上涨，建议从以下三方面调控：
                    1. 增加基础消耗品（如食物、建材）的回收渠道；
                    2. 限制每日金币产出上限，避免无限刷取；
                    3. 引入周期性限购商店，稳定关键物资价格。
                """.trimIndent(),
                mcId = "neko_mock_07",
            ),
            buildMind(
                title = "【模拟】希望加入成就与称号系统",
                nickName = "模拟玩家·徽章",
                status = MindStatus.APPROVED,
                content = "建议加入一套成就系统，玩家达成特定条件（如累计在线时长、建造方块数、击杀 Boss 等）后可解锁专属称号，称号展示在聊天与 Tab 列表中，能提升长期留存与目标感。",
            ),
            buildMind(
                title = "【模拟】主城节日装饰征集",
                nickName = "模拟玩家·节日",
                status = MindStatus.PENDING,
                content = "希望每逢现实节日（春节、万圣节、圣诞节等）都能给主城换上对应主题装饰，可以组织玩家一起搭建，既增加参与感也让主城更生动。",
                mcId = "neko_mock_08",
            ),
            buildMind(
                title = "【模拟】关于加强反外挂检测的建议",
                nickName = "模拟玩家·正义",
                status = MindStatus.PENDING,
                content = "近期疑似出现少量飞行与加速作弊行为，建议引入更严格的反作弊插件，并对异常移动、伤害数值等做日志记录，便于事后核查。",
            ),
            buildMind(
                title = "【模拟】玩家贡献度排行榜想法",
                nickName = "模拟玩家·榜单",
                status = MindStatus.APPROVED,
                content = "希望增加一个玩家贡献度排行榜，综合在线时长、活动参与、建筑作品等维度评分，每月公示前 10 名并给予限定称号，鼓励玩家积极贡献。",
                mcId = "neko_mock_09",
            ),
            buildMind(
                title = "【模拟】增设新人引导 NPC",
                nickName = "模拟玩家·向导",
                status = MindStatus.PENDING,
                content = "建议在出生点设置一个可交互的引导 NPC，通过对话形式介绍基本玩法、传送、领地与商店位置，新玩家第一次进入时自动触发，降低流失率。",
            ),
            buildMind(
                title = "【模拟】能否开启全服 PVP",
                nickName = "模拟玩家·刀客",
                status = MindStatus.REJECTED,
                content = "希望全服开启 PVP。",
                mcId = "neko_mock_10",
            ),
            buildMind(
                title = "【模拟】跨服私聊功能建议",
                nickName = "模拟玩家·信使",
                status = MindStatus.PENDING,
                content = "目前跨服只能公共聊天，希望增加跨服私聊功能，方便玩家在不同子服之间也能直接沟通，组队协作会更顺畅。",
            ),
            buildMind(
                title = "【模拟】主城背景音乐建议",
                nickName = "模拟玩家·音符",
                status = MindStatus.APPROVED,
                content = "希望主城能循环播放一段舒缓的背景音乐，音量可由玩家自行调节，营造更轻松的氛围，离开主城区域后自动停止。",
                mcId = "neko_mock_11",
            ),
            buildMind(
                title = "【模拟】市场交易税想法（已撤回）",
                nickName = "模拟玩家·账房",
                status = MindStatus.DELETED,
                content = "曾考虑对玩家市场交易收取少量税费用于活动奖金池，作者自行撤回。",
            ),
            buildMind(
                title = "【模拟】自定义头颅掉落",
                nickName = "模拟玩家·骷髅",
                status = MindStatus.APPROVED,
                content = "建议在特定 Boss 击杀后有概率掉落玩家头颅或定制头颅作为纪念品。",
                mcId = "neko_mock_12",
            ),
            buildMind(
                title = "【模拟】帮助命令优化",
                nickName = "模拟玩家·助手",
                status = MindStatus.PENDING,
                content = "现有 /help 命令信息过于密集，建议按分类拆分（基础、经济、领地、活动等），并支持点击文字执行命令，方便新手查阅。",
            ),
        )

        val baseTime = LocalDateTime.now().minusDays(30)
        minds.forEachIndexed { index, mind ->
            val time = baseTime.plusMinutes(index.toLong())
            mind.createTime = time
            mind.updateTime = time
        }

        mindRepository.saveAll(minds)
        println("已生成模拟想法数据：${minds.size} 条")
    }

    private fun seedObjectItems(): List<ObjectItem> {
        val hasMockData = objectItemRepository.findAll()
            .any { (it.title ?: "").startsWith(MOCK_PREFIX) }
        if (hasMockData) {
            return emptyList()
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
            buildObjectItem(
                title = "【模拟】新副本「深海神殿」设计",
                type = "副本",
                introduction = "设计一个适合 4 人组队的中型副本，含解谜与 Boss 战。",
                description = """
                    副本以深海神殿为主题，分三个阶段：
                    - 阶段一：水下通道解谜，需要团队配合开启闸门；
                    - 阶段二：守卫 Boss 战，含水域环境机制；
                    - 阶段三：最终 Boss 掉落限定装备与头颅。
                    现处于筹备阶段，正在敲定机制与掉落表。
                """.trimIndent(),
                status = ObjectItemStatus.PREPARING,
                leader = "模拟副本组·深渊",
                needMembers = listOf(
                    buildNeedMember("副本设计师", 2, "熟悉命令方块与机制设计"),
                    buildNeedMember("建筑师", 2, "擅长水下与神殿风格建筑"),
                ),
                tags = listOf("副本", "组队", "筹备中"),
                leaderMcId = "neko_mock_dungeon_01",
                contactInformation = "QQ群：100000003",
            ),
            buildObjectItem(
                title = "【模拟】服务器宣传视频制作",
                type = "宣传",
                introduction = "制作一支 3-5 分钟的服务器宣传短片。",
                description = "目标用于在 B 站、视频号等平台投放，吸引新玩家加入。需要剪辑、配音、剧本三条线的成员协同推进。",
                status = ObjectItemStatus.RECRUITING,
                leader = "模拟宣传组·镜头",
                needMembers = listOf(
                    buildNeedMember("视频剪辑", 2, "熟悉 PR/AE 等剪辑软件"),
                    buildNeedMember("剧本", 1, "负责文案与分镜"),
                    buildNeedMember("配音", 1, "声音清晰，可远程录制"),
                ),
                tags = listOf("宣传", "招募中", "长期"),
                leaderMcId = "neko_mock_promo_01",
                contactInformation = "Discord：promo#0002",
            ),
            buildObjectItem(
                title = "【模拟】玩家商店系统重构",
                type = "插件",
                introduction = "重构现有商店插件，新增分类与搜索功能。",
                description = "在保留原有数据的前提下优化界面与查询性能，预计两周内完成开发与测试。",
                status = ObjectItemStatus.APPROVED,
                leader = "模拟插件组·码农",
                needMembers = listOf(
                    buildNeedMember("Java 开发", 1, "熟悉 Vault 与 GUI 菜单开发"),
                ),
                tags = listOf("插件", "经济", "已立项"),
                leaderMcId = "neko_mock_plugin_02",
                contactInformation = "QQ：100000004",
            ),
            buildObjectItem(
                title = "【模拟】PVP 竞技场搭建",
                type = "建筑",
                introduction = "搭建一座可复用的 PVP 竞技场地。",
                description = """
                    场地要求：
                    - 支持 1v1 与 2v2 两种模式快速切换；
                    - 观众席与比赛区物理隔离；
                    - 配套计分与观战插件。
                """.trimIndent(),
                status = ObjectItemStatus.IN_PROGRESS,
                leader = "模拟建筑组·穹顶",
                needMembers = listOf(
                    buildNeedMember("建筑师", 2, "擅长竞技场类对称布局"),
                ),
                tags = listOf("PVP", "建筑", "进行中"),
                leaderMcId = "neko_mock_arena_01",
                contactInformation = "游戏内邮件：穹顶",
            ),
            buildObjectItem(
                title = "【模拟】雪原生存赛季地图",
                type = "生存",
                introduction = "为下个生存赛季准备一张雪原主题地图。",
                description = "正在评估地图规模与资源分布，尚未正式开工。",
                status = ObjectItemStatus.PREPARING,
                leader = "模拟生存组·霜",
                needMembers = listOf(
                    buildNeedMember("地形规划", 2),
                    buildNeedMember("资源平衡", 1, "负责矿物与生灵刷新配置"),
                ),
                tags = listOf("生存", "赛季", "筹备中"),
                leaderMcId = "neko_mock_survival_02",
            ),
            buildObjectItem(
                title = "【模拟】多语言翻译招募",
                type = "运营",
                introduction = "招募志愿者协助翻译服务器文案与帮助文档。",
                description = "主要面向英文与日文玩家，翻译内容包括主城告示牌、帮助菜单与活动公告。",
                status = ObjectItemStatus.RECRUITING,
                leader = "模拟运营组·译文",
                needMembers = listOf(
                    buildNeedMember("英文翻译", 2, "具备基础游戏术语储备"),
                    buildNeedMember("日文翻译", 1),
                    buildNeedMember("校对", 1, "负责统一术语与格式"),
                ),
                tags = listOf("运营", "翻译", "招募中"),
                leaderMcId = "neko_mock_i18n_01",
                contactInformation = "QQ群：100000005",
            ),
            buildObjectItem(
                title = "【模拟】新玩家上线礼包",
                type = "活动",
                introduction = "为新注册玩家准备一份上线礼包。",
                description = "礼包内含基础工具、食物与一张限定称号券，待活动组审核后正式发放。",
                status = ObjectItemStatus.PENDING,
                leader = "模拟活动组·礼包",
                tags = listOf("活动", "新玩家", "待审核"),
                leaderMcId = "neko_mock_gift_01",
            ),
            buildObjectItem(
                title = "【模拟】大型迷宫探险地图",
                type = "地图",
                introduction = "制作一座多层结构的大型迷宫地图。",
                description = "暂缓原因：当前人力不足以同时推进多个地图项目，排队等候。",
                status = ObjectItemStatus.PAUSED,
                leader = "模拟地图组·迷踪",
                needMembers = listOf(
                    buildNeedMember("地图设计", 2),
                ),
                tags = listOf("迷宫", "暂缓"),
                leaderMcId = "neko_mock_maze_01",
            ),
            buildObjectItem(
                title = "【模拟】数据统计面板开发",
                type = "插件",
                introduction = "开发一个 Web 端的服务器数据统计面板。",
                description = """
                    面板将展示：
                    - 在线人数与历史曲线；
                    - 各子服活跃度对比；
                    - 玩家贡献度排行。
                    目前后端接口已完成，前端开发进行中。
                """.trimIndent(),
                status = ObjectItemStatus.IN_PROGRESS,
                leader = "模拟插件组·图表",
                needMembers = listOf(
                    buildNeedMember("前端开发", 1, "熟悉 Vue 或 React"),
                    buildNeedMember("后端开发", 1, "熟悉 Kotlin/Spring"),
                ),
                tags = listOf("插件", "数据", "进行中"),
                leaderMcId = "neko_mock_stats_01",
                contactInformation = "Discord：stats#0003",
            ),
            buildObjectItem(
                title = "【模拟】主城音乐盒装置",
                type = "建筑",
                introduction = "在主城广场设置一座可交互的音乐盒装置。",
                description = "玩家点击后可播放预设曲目，由建筑组与红石组共同完成。",
                status = ObjectItemStatus.APPROVED,
                leader = "模拟建筑组·音砖",
                needMembers = listOf(
                    buildNeedMember("红石工程师", 1, "熟悉音符盒时序"),
                ),
                tags = listOf("主城", "音乐", "已立项"),
                leaderMcId = "neko_mock_music_01",
            ),
            buildObjectItem(
                title = "【模拟】服务器周年庆活动筹备",
                type = "活动",
                introduction = "筹备服务器周年庆系列活动。",
                description = "正在收集玩家建议，规划活动流程、奖励发放与现场节目。",
                status = ObjectItemStatus.PREPARING,
                leader = "模拟活动组·庆典",
                needMembers = listOf(
                    buildNeedMember("活动策划", 2, "有线上活动组织经验"),
                    buildNeedMember("主持", 1, "活动当天负责流程串场"),
                ),
                tags = listOf("活动", "周年庆", "筹备中"),
                leaderMcId = "neko_mock_anniv_01",
                contactInformation = "QQ群：100000006",
            ),
            buildObjectItem(
                title = "【模拟】大型 RPG 剧情副本",
                type = "周边",
                introduction = "尝试制作一套完整 RPG 剧情副本。",
                description = "未通过原因：开发与维护成本过高，且与服务器当前定位不符，暂不立项。",
                status = ObjectItemStatus.REJECTED,
                leader = "模拟周边组·编剧",
                tags = listOf("RPG", "已驳回"),
                leaderMcId = "neko_mock_rpg_01",
            ),
        )

        objectItemRepository.saveAll(items)
        println("已生成模拟项目数据：${items.size} 条")
        return items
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

    private fun seedUpdates(items: List<ObjectItem>) {
        val hasMockData = objectItemUpdateRepository.findAll()
            .any { (it.title ?: "").startsWith(MOCK_PREFIX) }
        if (hasMockData) {
            return
        }

        val itemIds = resolveMockItemIds(items)
        if (itemIds.size < MIN_ITEM_COUNT) {
            return
        }

        val updates = listOf(
            buildUpdate(
                objectItemId = itemIds[0],
                title = "【模拟】喷泉主体结构搭建完成",
                content = "广场中央圆形喷泉已完成主体搭建，目前正在调试水柱高度与灯光配色。",
                imageUrl = "https://example.neko.backend/mock/fountain-stage1.png",
                status = ObjectItemUpdateStatus.APPROVED,
            ),
            buildUpdate(
                objectItemId = itemIds[0],
                title = "【模拟】广场灯柱环廊进度过半",
                content = "四个方向的灯柱环廊已完成两个，预计下周全部立柱到位。",
                status = ObjectItemUpdateStatus.APPROVED,
            ),
            buildUpdate(
                objectItemId = itemIds[0],
                title = "【模拟】内饰团队招募中",
                content = "广场周边建筑内部装修启动在即，急需 2 名内饰师加入。",
                status = ObjectItemUpdateStatus.PENDING,
            ),
            buildUpdate(
                objectItemId = itemIds[1],
                title = "【模拟】刷怪塔产线效率测试通过",
                content = "在 1.20 版本下实测每小时产线稳定，附原理图与测试截图。",
                imageUrl = "https://example.neko.backend/mock/mob-farm-test.png",
                status = ObjectItemUpdateStatus.APPROVED,
            ),
            buildUpdate(
                objectItemId = itemIds[1],
                title = "【模拟】初版压缩方案废弃记录",
                content = "早期采用的实体压缩方案在高压服下存在卡顿，已切换为新方案。",
                status = ObjectItemUpdateStatus.REJECTED,
            ),
            buildUpdate(
                objectItemId = itemIds[2],
                title = "【模拟】新区地图选址已确定",
                content = "经过多轮踏勘，新区生存地图选定在主城东南方向的海岛群。",
                status = ObjectItemUpdateStatus.APPROVED,
            ),
            buildUpdate(
                objectItemId = itemIds[3],
                title = "【模拟】插件功能原型开发中",
                content = "一键整理与槽位锁定的核心逻辑已完成，正在进行 GUI 设计。",
                status = ObjectItemUpdateStatus.PENDING,
            ),
            buildUpdate(
                objectItemId = itemIds[7],
                title = "【模拟】第一关跑酷挑战完工",
                content = "入门级跑酷关卡已搭建完成并通过内部测试，难度适中。",
                imageUrl = "https://example.neko.backend/mock/parkour-stage1.png",
                status = ObjectItemUpdateStatus.APPROVED,
            ),
            buildUpdate(
                objectItemId = itemIds[7],
                title = "【模拟】旧版跑酷记录（已归档）",
                content = "初版跑酷地图设计稿，已被新版替代并归档。",
                status = ObjectItemUpdateStatus.DELETED,
            ),
            buildUpdate(
                objectItemId = itemIds[8],
                title = "【模拟】副本三阶段机制设计稿完成",
                content = "深海神殿副本的解谜、守卫战、最终 Boss 三阶段机制设计稿已定稿。",
                status = ObjectItemUpdateStatus.APPROVED,
            ),
            buildUpdate(
                objectItemId = itemIds[11],
                title = "【模拟】竞技场主体框架搭建中",
                content = "PVP 竞技场的对称主体框架已搭建过半，观众席基础同步推进。",
                imageUrl = "https://example.neko.backend/mock/arena-frame.png",
                status = ObjectItemUpdateStatus.APPROVED,
            ),
            buildUpdate(
                objectItemId = itemIds[16],
                title = "【模拟】统计面板后端接口已上线",
                content = "在线人数、活跃度、贡献度三类接口已完成并接入测试环境。",
                status = ObjectItemUpdateStatus.APPROVED,
            ),
            buildUpdate(
                objectItemId = itemIds[16],
                title = "【模拟】前端图表组件选型调研",
                content = "正在对比 ECharts 与 Chart.js，待确定后进入前端开发。",
                status = ObjectItemUpdateStatus.PENDING,
            ),
        )

        objectItemUpdateRepository.saveAll(updates)
        println("已生成模拟项目动态数据：${updates.size} 条")
    }

    private fun seedComments(items: List<ObjectItem>) {
        val hasMockData = objectItemCommentRepository.findAll()
            .any { (it.content ?: "").startsWith(MOCK_PREFIX) }
        if (hasMockData) {
            return
        }

        val itemIds = resolveMockItemIds(items)
        if (itemIds.size < MIN_ITEM_COUNT) {
            return
        }

        val comments = listOf(
            buildComment(itemIds[0], "模拟玩家·路人甲", "【模拟】广场翻新后一定很壮观，期待！", ObjectItemCommentStatus.APPROVED),
            buildComment(itemIds[0], "模拟玩家·建筑党", "【模拟】如果需要帮忙做内饰可以联系我。", ObjectItemCommentStatus.APPROVED),
            buildComment(itemIds[0], "模拟玩家·新人", "【模拟】请问喷泉广场预计什么时候完工？", ObjectItemCommentStatus.PENDING),
            buildComment(itemIds[1], "模拟玩家·生存党", "【模拟】刷怪塔效率如何？期待后续教程。", ObjectItemCommentStatus.APPROVED),
            buildComment(itemIds[1], "模拟玩家·刷屏", "【模拟】（内容违规，已屏蔽）", ObjectItemCommentStatus.REJECTED),
            buildComment(itemIds[3], "模拟玩家·整理控", "【模拟】一键整理太需要了，强烈支持。", ObjectItemCommentStatus.APPROVED),
            buildComment(itemIds[7], "模拟玩家·跳跃", "【模拟】第一关难度适中，好评。", ObjectItemCommentStatus.APPROVED),
            buildComment(itemIds[7], "模拟玩家·萌新", "【模拟】第三关太难了呜呜，求降低难度。", ObjectItemCommentStatus.APPROVED),
            buildComment(itemIds[8], "模拟玩家·组队", "【模拟】深海副本听起来很有意思，求组队。", ObjectItemCommentStatus.APPROVED),
            buildComment(itemIds[8], "模拟玩家·坦克", "【模拟】我可以当坦克，有副本经验。", ObjectItemCommentStatus.PENDING),
            buildComment(itemIds[11], "模拟玩家·PK", "【模拟】竞技场什么时候开放？很期待。", ObjectItemCommentStatus.APPROVED),
            buildComment(itemIds[16], "模拟玩家·数据控", "【模拟】统计面板非常有用，给开发者点赞。", ObjectItemCommentStatus.APPROVED),
            buildComment(itemIds[16], "模拟玩家·占位", "【模拟】（测试评论，已删除）", ObjectItemCommentStatus.DELETED),
        )

        objectItemCommentRepository.saveAll(comments)
        println("已生成模拟项目评论数据：${comments.size} 条")
    }

    private fun seedApplications(items: List<ObjectItem>) {
        val hasMockData = joinApplicationRepository.findAll()
            .any { (it.reason ?: "").startsWith(MOCK_PREFIX) }
        if (hasMockData) {
            return
        }

        val itemIds = resolveMockItemIds(items)
        if (itemIds.size < MIN_ITEM_COUNT) {
            return
        }

        val applications = listOf(
            buildApplication(
                objectItemId = itemIds[0],
                nickName = "模拟玩家·砌墙",
                mcId = "neko_mock_apply_01",
                contact = "QQ：100000010",
                reason = "【模拟】有三年中式建筑经验，希望能加入喷泉广场项目。",
                status = JoinApplicationStatus.PENDING,
            ),
            buildApplication(
                objectItemId = itemIds[0],
                nickName = "模拟玩家·绿植",
                mcId = "neko_mock_apply_02",
                contact = "Discord：green#0004",
                reason = "【模拟】擅长地形与植被点缀，已收到负责人联系。",
                status = JoinApplicationStatus.CONTACTED,
            ),
            buildApplication(
                objectItemId = itemIds[1],
                nickName = "模拟玩家·时序",
                mcId = "neko_mock_apply_03",
                contact = "QQ：100000011",
                reason = "【模拟】精通红石时序控制，想参与刷怪塔项目。",
                status = JoinApplicationStatus.PENDING,
            ),
            buildApplication(
                objectItemId = itemIds[1],
                nickName = "模拟玩家·测试",
                mcId = "neko_mock_apply_04",
                contact = "QQ：100000012",
                reason = "【模拟】可负责效率与稳定性测试，已通过。",
                status = JoinApplicationStatus.ACCEPTED,
            ),
            buildApplication(
                objectItemId = itemIds[3],
                nickName = "模拟玩家·码农",
                mcId = "neko_mock_apply_05",
                contact = "QQ：100000013",
                reason = "【模拟】熟悉 Bukkit API，想参与背包插件开发。",
                status = JoinApplicationStatus.PENDING,
            ),
            buildApplication(
                objectItemId = itemIds[8],
                nickName = "模拟玩家·深渊",
                mcId = "neko_mock_apply_06",
                contact = "Discord：abyss#0005",
                reason = "【模拟】对副本设计很感兴趣，有解谜设计经验。",
                status = JoinApplicationStatus.PENDING,
            ),
            buildApplication(
                objectItemId = itemIds[8],
                nickName = "模拟玩家·水军",
                mcId = "neko_mock_apply_07",
                contact = "QQ：100000014",
                reason = "【模拟】理由不充分，已拒绝。",
                status = JoinApplicationStatus.REJECTED,
            ),
            buildApplication(
                objectItemId = itemIds[11],
                nickName = "模拟玩家·对称",
                mcId = "neko_mock_apply_08",
                contact = "QQ：100000015",
                reason = "【模拟】擅长对称布局建筑，想参与竞技场搭建。",
                status = JoinApplicationStatus.PENDING,
            ),
            buildApplication(
                objectItemId = itemIds[13],
                nickName = "模拟玩家·双语",
                mcId = "neko_mock_apply_09",
                contact = "Discord：i18n#0006",
                reason = "【模拟】英语翻译，已联系确认排期。",
                status = JoinApplicationStatus.CONTACTED,
            ),
            buildApplication(
                objectItemId = itemIds[13],
                nickName = "模拟玩家·校对",
                mcId = "neko_mock_apply_10",
                contact = "QQ：100000016",
                reason = "【模拟】可以做日文翻译与术语校对。",
                status = JoinApplicationStatus.PENDING,
            ),
        )

        joinApplicationRepository.saveAll(applications)
        println("已生成模拟加入申请数据：${applications.size} 条")
    }

    private fun resolveMockItemIds(items: List<ObjectItem>): List<Int> {
        val fromSaved = items.mapNotNull { it.id }
        if (fromSaved.isNotEmpty()) {
            return fromSaved
        }
        return objectItemRepository.findAll()
            .filter { (it.title ?: "").startsWith(MOCK_PREFIX) }
            .mapNotNull { it.id }
    }

    private fun buildUpdate(
        objectItemId: Int,
        title: String,
        content: String? = null,
        imageUrl: String? = null,
        status: ObjectItemUpdateStatus = ObjectItemUpdateStatus.PENDING,
    ): ObjectItemUpdate = ObjectItemUpdate().also {
        it.objectItemId = objectItemId
        it.title = title
        it.content = content
        it.imageUrl = imageUrl
        it.status = status
    }

    private fun buildComment(
        objectItemId: Int,
        nickName: String?,
        content: String,
        status: ObjectItemCommentStatus = ObjectItemCommentStatus.PENDING,
    ): ObjectItemComment = ObjectItemComment().also {
        it.objectItemId = objectItemId
        it.nickName = nickName
        it.content = content
        it.status = status
    }

    private fun buildApplication(
        objectItemId: Int,
        nickName: String,
        mcId: String,
        contact: String,
        reason: String,
        status: JoinApplicationStatus = JoinApplicationStatus.PENDING,
    ): JoinApplication = JoinApplication().also {
        it.objectItemId = objectItemId
        it.nickName = nickName
        it.mcId = mcId
        it.contact = contact
        it.reason = reason
        it.status = status
    }

    private companion object {
        /** 模拟记录的标题前缀，用于幂等去重。 */
        private const val MOCK_PREFIX = "【模拟】"

        /** 子资源模拟数据引用的最大项目索引为 16，至少需要 17 个项目才会落库。 */
        private const val MIN_ITEM_COUNT = 17
    }
}
