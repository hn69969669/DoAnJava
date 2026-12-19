package vn.goctin.content;

import org.springframework.data.jpa.repository.*;
import java.util.*;

public interface ItemSourceRepository extends JpaRepository<ItemSource, Long> {
    Optional<ItemSource> findBySourceIdAndFeedId(long source, String feedId);
    Optional<ItemSource> findByItemIdAndSourceId(long item, long source);
    @Query("select i from ItemSource i join fetch i.source where i.item.id in :items order by i.source.id")
    List<ItemSource> withSources(Collection<Long> items);
}
