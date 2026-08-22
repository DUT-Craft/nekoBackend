package top.foxball.nekobackend

import org.junit.jupiter.api.MethodOrderer
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestMethodOrder
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import top.foxball.nekobackend.datasource.jdbc.project.MindRepository
import top.foxball.nekobackend.handlder.ParamErrorException
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemRepository
import top.foxball.nekobackend.service.project.JoinApplicationManagementService
import top.foxball.nekobackend.service.project.JoinApplicationSaveRequest
import top.foxball.nekobackend.service.project.JoinApplicationService
import top.foxball.nekobackend.service.project.MindSaveRequest
import top.foxball.nekobackend.service.project.ObjectItemSaveRequest
import top.foxball.nekobackend.service.project.ObjectItemManageVerifyRequest
import top.foxball.nekobackend.service.project.ObjectItemService
import top.foxball.nekobackend.service.project.ObjectItemUpdateRequest
import top.foxball.nekobackend.service.project.NeedMemberItemRequest
import top.foxball.nekobackend.service.project.MindService
import org.springframework.security.test.context.support.WithMockUser

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class ProjectAccessControlIntegrationTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val mindRepository: MindRepository,
    @Autowired private val objectItemRepository: ObjectItemRepository,
    @Autowired private val mindService: MindService,
    @Autowired private val objectItemService: ObjectItemService,
    @Autowired private val joinApplicationService: JoinApplicationService,
    @Autowired private val joinApplicationManagementService: JoinApplicationManagementService,
) {

    @Test
    @Order(1)
    fun `test profile does not write demo data`() {
        assertTrue(mindRepository.findAll().isEmpty())
        assertTrue(objectItemRepository.findAll().isEmpty())
    }

    @Test
    @Order(2)
    fun `health endpoint works with the default JSON negotiation`() {
        mockMvc.perform(get("/actuator/health"))
            .andExpect(status().isOk)
    }

    @Test
    @Order(3)
    fun `unauthenticated callers cannot modify public submissions`() {
        val mind = mindService.save(MindSaveRequest(title = "Idea", content = "Initial content"))
        val project = objectItemService.save(
            ObjectItemSaveRequest(
                title = "Project",
                type = "Build",
                controlPassword = "project-control-password",
            ),
        )

        mockMvc.perform(
            put("/api/project/minds/${mind.id}")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Modified\"}"),
        ).andExpect(status().isUnauthorized)

        mockMvc.perform(
            put("/api/project/object-items/${project.id}")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Modified\"}"),
        ).andExpect(status().isUnauthorized)
    }

    @Test
    @Order(4)
    fun `new project control passwords are not stored in plaintext`() {
        val controlPassword = "project-control-password"
        val project = objectItemService.save(
            ObjectItemSaveRequest(
                title = "Protected project",
                type = "Build",
                controlPassword = controlPassword,
            ),
        )

        val persisted = objectItemRepository.findById(project.id!!).orElseThrow()
        assertTrue(persisted.controlPassword != controlPassword)
    }

    @Test
    @Order(5)
    fun `updated project control passwords are not stored in plaintext`() {
        val project = objectItemService.save(
            ObjectItemSaveRequest(
                title = "Updated password project",
                type = "Build",
                controlPassword = "project-control-password",
            ),
        )
        val projectId = requireNotNull(project.id)

        objectItemService.update(
            projectId,
            ObjectItemUpdateRequest(controlPassword = "updated-control-password"),
        )

        val persisted = objectItemRepository.findById(projectId).orElseThrow()
        assertTrue(persisted.controlPassword != "updated-control-password")
        assertTrue(persisted.controlPassword?.startsWith("$2") == true)
    }

    @Test
    @Order(6)
    fun `join applications must use an open recruitment position and respect capacity`() {
        val controlPassword = "project-control-password"
        val project = objectItemService.save(
            ObjectItemSaveRequest(
                title = "Recruiting project",
                type = "Build",
                needMembers = listOf(NeedMemberItemRequest(skill = "Builder", number = 1)),
                controlPassword = controlPassword,
            ),
        )
        val projectId = requireNotNull(project.id)
        objectItemService.update(projectId, ObjectItemUpdateRequest(status = top.foxball.nekobackend.datasource.jdbc.project.ObjectItemStatus.RECRUITING))

        assertThrows(ParamErrorException::class.java) {
            joinApplicationService.create(
                projectId,
                JoinApplicationSaveRequest(
                    nickName = "Visitor",
                    mcId = "visitor-invalid",
                    contact = "contact",
                    reason = "reason",
                    skill = "Redstone",
                ),
            )
        }

        val first = joinApplicationService.create(
            projectId,
            JoinApplicationSaveRequest(
                nickName = "Builder One",
                mcId = "builder-one",
                contact = "contact",
                reason = "reason",
                skill = "builder",
            ),
        )
        val second = joinApplicationService.create(
            projectId,
            JoinApplicationSaveRequest(
                nickName = "Builder Two",
                mcId = "builder-two",
                contact = "contact",
                reason = "reason",
                skill = "BUILDER",
            ),
        )

        joinApplicationManagementService.accept(
            projectId,
            requireNotNull(first.id),
            ObjectItemManageVerifyRequest(controlPassword),
        )

        assertThrows(ParamErrorException::class.java) {
            joinApplicationManagementService.accept(
                projectId,
                requireNotNull(second.id),
                ObjectItemManageVerifyRequest(controlPassword),
            )
        }
    }

    @Test
    @Order(7)
    @WithMockUser(roles = ["ADMIN"])
    fun `global admin can access join application endpoints`() {
        val project = objectItemService.save(
            ObjectItemSaveRequest(
                title = "Admin join project",
                type = "Build",
                needMembers = listOf(NeedMemberItemRequest(skill = "Builder", number = 1)),
                controlPassword = "project-control-password",
            ),
        )
        val projectId = requireNotNull(project.id)
        objectItemService.update(projectId, ObjectItemUpdateRequest(status = top.foxball.nekobackend.datasource.jdbc.project.ObjectItemStatus.RECRUITING))
        val application = joinApplicationService.create(
            projectId,
            JoinApplicationSaveRequest(
                nickName = "Admin Visitor",
                mcId = "admin-visitor",
                contact = "contact",
                reason = "reason",
                skill = "Builder",
            ),
        )
        val applicationId = requireNotNull(application.id)

        mockMvc.perform(get("/api/admin/object-items/$projectId/join-applications"))
            .andExpect(status().isOk)

        mockMvc.perform(post("/api/admin/object-items/$projectId/join-applications/$applicationId/accept"))
            .andExpect(status().isOk)
    }

    @Test
    @Order(8)
    fun `cors accepts configured development origins and rejects unknown origins`() {
        mockMvc.perform(
            options("/api/project/object-items")
                .header("Origin", "http://127.0.0.1:3310")
                .header("Access-Control-Request-Method", "GET"),
        ).andExpect(status().isOk)
            .andExpect(header().string("Access-Control-Allow-Origin", "http://127.0.0.1:3310"))
            .andExpect(header().string("Access-Control-Allow-Credentials", "true"))

        mockMvc.perform(
            options("/api/project/object-items")
                .header("Origin", "https://untrusted.example")
                .header("Access-Control-Request-Method", "GET"),
        ).andExpect(status().isForbidden)
    }

    @Test
    @Order(9)
    fun `hidden projects reject public comments and join applications`() {
        val project = objectItemService.save(
            ObjectItemSaveRequest(
                title = "Pending project",
                type = "Build",
                controlPassword = "project-control-password",
            ),
        )

        mockMvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                "/api/project/object-items/${project.id}/comments",
            )
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nickName\":\"Visitor\",\"content\":\"Comment\"}"),
        ).andExpect(status().isNotFound)

        mockMvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                "/api/project/object-items/${project.id}/join-applications",
            )
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"nickName\":\"Visitor\",\"mcId\":\"visitor\",\"contact\":\"contact\",\"reason\":\"reason\",\"skill\":\"Builder\"}",
                ),
        ).andExpect(status().isNotFound)
    }

    @Test
    @Order(10)
    fun `public project responses retain cover image and progress`() {
        val coverImageUrl = "/file/2026/08/12/project-cover.png"
        val project = objectItemService.save(
            ObjectItemSaveRequest(
                title = "Cover project",
                type = "Build",
                coverImageUrl = coverImageUrl,
                progress = 68,
                controlPassword = "project-control-password",
            ),
        )
        val projectId = requireNotNull(project.id)
        objectItemService.update(
            projectId,
            ObjectItemUpdateRequest(
                status = top.foxball.nekobackend.datasource.jdbc.project.ObjectItemStatus.IN_PROGRESS,
            ),
        )

        mockMvc.perform(get("/api/project/object-items/$projectId"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.coverImageUrl").value(coverImageUrl))
            .andExpect(jsonPath("$.data.progress").value(68))

        mockMvc.perform(
            get("/api/project/object-items")
                .param("ids", projectId.toString())
                .param("page", "0")
                .param("size", "1"),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.content[0].coverImageUrl").value(coverImageUrl))
            .andExpect(jsonPath("$.data.content[0].progress").value(68))
    }
}
