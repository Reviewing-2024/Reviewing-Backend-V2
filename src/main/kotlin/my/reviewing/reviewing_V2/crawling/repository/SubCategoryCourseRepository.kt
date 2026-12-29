package my.reviewing.reviewing_V2.crawling.repository

import my.reviewing.reviewing_V2.crawling.entity.Course
import my.reviewing.reviewing_V2.crawling.entity.SubCategory
import my.reviewing.reviewing_V2.crawling.entity.SubCategoryCourse
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query

interface SubCategoryCourseRepository : JpaRepository<SubCategoryCourse, Long> {
    fun findByCourseAndSubCategory(course: Course, subCategory: SubCategory): SubCategoryCourse?
    fun findByCourse(course: Course): List<SubCategoryCourse>

    @Query("SELECT sc FROM SubCategoryCourse sc JOIN FETCH sc.subCategory s JOIN FETCH s.category WHERE sc.course IN :courses")
    fun findByCourseInWithSubCategoryAndCategory(courses: List<Course>): List<SubCategoryCourse>
}
