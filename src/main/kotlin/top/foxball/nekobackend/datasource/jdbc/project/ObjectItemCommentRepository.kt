package top.foxball.nekobackend.datasource.jdbc.project

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

/** 项目评论数据访问接口。 */
@Repository
interface ObjectItemCommentRepository : JpaRepository<ObjectItemComment, Int> {
    fun findByObjectItemId(objectItemId: Int): List<ObjectItemComment>

    fun findByObjectItemIdAndStatus(objectItemId: Int, status: ObjectItemCommentStatus): List<ObjectItemComment>
}
