package top.foxball.nekobackend.service.impl

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemRepository
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemStatus
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemUpdate
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemUpdateRepository
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemUpdateStatus
import top.foxball.nekobackend.handlder.ParamErrorException
import top.foxball.nekobackend.handlder.ResourceNotFoundException
import top.foxball.nekobackend.security.SecurityContexts
import top.foxball.nekobackend.service.project.ObjectItemUpdateResponse
import top.foxball.nekobackend.service.project.ObjectItemUpdateService

@Service
class ObjectItemUpdateServiceImpl(
    private val objectItemRepository: ObjectItemRepository,
    private val objectItemUpdateRepository: ObjectItemUpdateRepository,
) : ObjectItemUpdateService {

    @Transactional(readOnly = true)
    override fun findByObjectItem(objectItemId: Int, status: ObjectItemUpdateStatus?): List<ObjectItemUpdateResponse> {
        val resolvedItemId = requirePositiveItemId(objectItemId)
        val effectiveStatus = if (SecurityContexts.isAdmin()) {
            status ?: ObjectItemUpdateStatus.APPROVED
        } else {
            ObjectItemUpdateStatus.APPROVED
        }
        loadVisibleObjectItem(resolvedItemId)

        return objectItemUpdateRepository.findByObjectItemIdAndStatus(resolvedItemId, effectiveStatus)
            .asSequence()
            .sortedBy { it.id ?: Int.MAX_VALUE }
            .map { it.toResponse() }
            .toList()
    }

    @Transactional(readOnly = true)
    override fun findApproved(): List<ObjectItemUpdateResponse> {
        return objectItemUpdateRepository.findByStatus(ObjectItemUpdateStatus.APPROVED)
            .asSequence()
            .sortedBy { it.id ?: Int.MAX_VALUE }
            .map { it.toResponse() }
            .toList()
    }

    private fun loadVisibleObjectItem(objectItemId: Int) {
        val item = objectItemRepository.findById(objectItemId)
            .orElseThrow { ResourceNotFoundException("Project does not exist") }
        if (!SecurityContexts.isAdmin() && item.status !in PUBLIC_STATUSES) {
            throw ResourceNotFoundException("Project does not exist")
        }
    }

    private fun requirePositiveItemId(objectItemId: Int): Int {
        if (objectItemId <= 0) {
            throw ParamErrorException("项目条目 ID 必须大于 0")
        }
        return objectItemId
    }

    private companion object {
        private val PUBLIC_STATUSES = setOf(
            ObjectItemStatus.APPROVED,
            ObjectItemStatus.PREPARING,
            ObjectItemStatus.RECRUITING,
            ObjectItemStatus.IN_PROGRESS,
            ObjectItemStatus.PAUSED,
        )
    }

    private fun ObjectItemUpdate.toResponse(): ObjectItemUpdateResponse {
        return ObjectItemUpdateResponse(
            id = id,
            objectItemId = objectItemId,
            title = title,
            content = content,
            imageUrl = imageUrl,
            status = status,
            createTime = createTime,
            updateTime = updateTime,
        )
    }
}
