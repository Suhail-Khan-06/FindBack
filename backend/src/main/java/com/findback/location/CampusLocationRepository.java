package com.findback.location;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CampusLocationRepository extends JpaRepository<CampusLocation, String> {

    List<CampusLocation> findAllByOrderBySortOrderAsc();
}
