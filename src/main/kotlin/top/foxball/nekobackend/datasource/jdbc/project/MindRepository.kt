package top.foxball.nekobackend.datasource.jdbc.project

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import org.springframework.stereotype.Repository

/** 想法数据访问接口。 */
@Repository
interface MindRepository : JpaRepository<Mind, Int>, JpaSpecificationExecutor<Mind> {
    fun findByStatus(status: MindStatus): List<Mind>

    fun countByStatus(status: MindStatus): Long

    fun findByStatusIn(statuses: Collection<MindStatus>): List<Mind>

    fun findByMcId(mcId: String): List<Mind>

    fun findByTitleContainingIgnoreCase(title: String): List<Mind>

    fun findByNickNameContainingIgnoreCase(nickName: String): List<Mind>
}
