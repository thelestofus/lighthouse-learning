package com.lighthouse.learning.catalog;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class CourseUsageQuery {

    private final CourseService courses;
    private final JdbcClient jdbc;

    record Usage(long voluntary, long mandatory, long recommended, long requests, List<String> paths) {
    }

    @Transactional(readOnly = true)
    public Usage get(String courseId) {
        courses.get(courseId);
        List<String> paths = jdbc.sql("""
                select p.name from learning.learning_path p
                where exists (select 1 from learning.learning_path_module m
                    where m.path_id = p.path_id and m.course_id = :courseId)
                order by p.name, p.path_id
                """).param("courseId", courseId).query(String.class).list();
        return jdbc.sql("""
                select count(*) filter (where type = 'VOLUNTARY') as voluntary,
                       count(*) filter (where type = 'MANDATORY') as mandatory,
                       count(*) filter (where type = 'RECOMMENDED') as recommended,
                       (select count(*) from learning.training_request where course_id = :courseId) as requests
                from learning.assignment where course_id = :courseId
                """).param("courseId", courseId).query((rs, row) -> new Usage(rs.getLong("voluntary"),
                        rs.getLong("mandatory"), rs.getLong("recommended"), rs.getLong("requests"), paths)).single();
    }
}
