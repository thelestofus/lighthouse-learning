package com.lighthouse.learning.catalog;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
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
}
