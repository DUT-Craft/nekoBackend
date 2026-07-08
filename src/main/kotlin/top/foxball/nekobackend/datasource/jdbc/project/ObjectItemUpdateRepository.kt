package top.foxball.nekobackend.datasource.jdbc.project

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

/** 项目动态数据访问接口。 */
@Repository
interface ObjectItemUpdateRepository : JpaRepository<ObjectItemUpdate, Int> {
    fun findByObjectItemId(objectItemId: Int): List<ObjectItemUpdate>

    fun findByObjectItemIdAndStatus(objectItemId: Int, status: ObjectItemUpdateStatus): List<ObjectItemUpdate>

    /** 按状态查询全部项目动态（跨项目）。 */
    fun findByStatus(status: ObjectItemUpdateStatus): List<ObjectItemUpdate>
}
