package com.lighthouse.learning.access;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface PlatformAccessRepository extends JpaRepository<PlatformAccess, String> {

    List<PlatformAccess> findByPersonIdIn(Collection<UUID> personIds);

    boolean existsByPersonIdAndPlatform(UUID personId, String platform);

    @Query("select distinct a.platform from PlatformAccess a order by a.platform")
    List<String> findPlatforms();
}
