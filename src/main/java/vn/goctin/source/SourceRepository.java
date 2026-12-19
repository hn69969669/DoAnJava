package vn.goctin.source;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface SourceRepository extends JpaRepository<SourceTarget, Long> {
    Optional<SourceTarget> findByCatalogKey(String key);
}
