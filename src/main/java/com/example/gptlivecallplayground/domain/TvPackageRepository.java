package com.example.gptlivecallplayground.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TvPackageRepository extends JpaRepository<TvPackage, Long> {

    @Query("select p from TvPackage p left join fetch p.channels where lower(p.name) = lower(:name)")
    Optional<TvPackage> findWithChannelsByName(@Param("name") String name);

    @Query("select p.name from TvPackage p order by p.monthlyPrice")
    List<String> findAllNames();
}
