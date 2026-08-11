package top.foxball.nekobackend.datasource.jdbc.project

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

/** 项目加入申请数据访问接口。 */
@Repository
interface JoinApplicationRepository : JpaRepository<JoinApplication, Int> {
    fun findByObjectItemId(objectItemId: Int): List<JoinApplication>

    fun findByObjectItemIdAndStatus(objectItemId: Int, status: JoinApplicationStatus): List<JoinApplication>

    fun countByObjectItemIdAndSkillIgnoreCaseAndStatus(
        objectItemId: Int,
        skill: String,
        status: JoinApplicationStatus,
    ): Long
}
