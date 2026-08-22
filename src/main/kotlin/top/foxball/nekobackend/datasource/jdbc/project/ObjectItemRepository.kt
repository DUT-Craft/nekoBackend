package top.foxball.nekobackend.datasource.jdbc.project

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

/** 项目条目数据访问接口。 */
@Repository
interface ObjectItemRepository : JpaRepository<ObjectItem, Int>, JpaSpecificationExecutor<ObjectItem> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select objectItem from ObjectItem objectItem where objectItem.id = :id")
    fun findByIdForUpdate(@Param("id") id: Int): ObjectItem?

    fun findByStatus(status: ObjectItemStatus): List<ObjectItem>

    fun countByStatus(status: ObjectItemStatus): Long

    fun findByType(type: String): List<ObjectItem>

    fun findByLeaderMcId(leaderMcId: String): List<ObjectItem>

    fun findByTitleContainingIgnoreCase(title: String): List<ObjectItem>
}
