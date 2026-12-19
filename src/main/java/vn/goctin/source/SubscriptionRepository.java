package vn.goctin.source;

import org.springframework.data.jpa.repository.*;
import java.util.*;

interface SubscriptionRepository extends JpaRepository<Subscription, Long> {
    Optional<Subscription> findByProfileIdAndSourceId(long profile, long source);
    @Query("select s.source.id from Subscription s where s.profile.id = :profile")
    List<Long> sourceIds(long profile);
}
