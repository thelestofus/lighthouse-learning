package com.lighthouse.learning.catalog;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface CourseRepository extends JpaRepository<Course, String> {

    @Query("""
            select c from Course c
            where (:query = '' or lower(c.title) like concat('%', :query, '%') escape '\\'
                   or lower(c.courseId) like concat('%', :query, '%') escape '\\'
                   or lower(c.providerContentId) like concat('%', :query, '%') escape '\\')
              and (:provider = '' or lower(c.provider) = :provider)
              and (:active is null or c.active = :active)
            """)
    Page<Course> search(@Param("query") String query, @Param("provider") String provider,
            @Param("active") Boolean active, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Course c where c.courseId = :courseId")
    Optional<Course> findForUpdate(@Param("courseId") String courseId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Course c set c.coverKey = :coverKey, c.coverContentType = :contentType where c.courseId = :courseId")
    int updateCover(@Param("courseId") String courseId, @Param("coverKey") String coverKey, @Param("contentType") String contentType);
}
