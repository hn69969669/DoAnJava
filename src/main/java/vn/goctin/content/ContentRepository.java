package vn.goctin.content;

import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import java.util.*;
import java.util.stream.Stream;

public interface ContentRepository extends JpaRepository<ContentItem, Long> {
    @Query("select c from ContentItem c join c.rssUrlKeys urlKey where urlKey = :key")
    Optional<ContentItem> findByRssUrlKey(String key);

    Optional<ContentItem> findByIdAndPlatformAndAvailableTrue(long id, String platform);

    String ORDER = " order by c.feedTime desc, c.id desc";
    String FOLLOWED = """
        from ContentItem c where c.available = true and exists (
            select i.id from ItemSource i where i.item = c and i.source.id in :catalogIds
        )
        """;
    @Query("select c " + FOLLOWED + ORDER)
    Slice<ContentItem> followedSlice(Collection<Long> catalogIds, Pageable pageable);

    String MEMBERS = """
        from ContentItem c where c.available = true and c.id in (
            select i.item.id from ItemSource i where i.source.id in :catalogIds
        )
        """;
    @Query("select c " + MEMBERS + ORDER)
    Slice<ContentItem> multiFeedSlice(Collection<Long> catalogIds, Pageable pageable);

    record Candidate(Long id, String title, String excerpt, String publisher) {}

    @Query("select c.id, c.title, c.excerpt, c.publisher from ItemSource i join i.item c "
        + "where i.source.id = :source and c.available = true" + ORDER)
    Stream<Candidate> sourceCandidates(long source);

    @Query("select c.id, c.title, c.excerpt, c.publisher " + MEMBERS + """
         and (:unreadOnly = false or not exists (
             select 1 from UserItemState u where u.id.profileId = :profile
                 and u.id.itemId = c.id and u.readAt is not null
         ))
        """ + ORDER)
    Stream<Candidate> candidates(long profile, Collection<Long> catalogIds, boolean unreadOnly);

    @Query("select c.id, c.title, c.excerpt, c.publisher from ContentItem c "
        + "where c.available = true and c.platform = 'NEWS' and c.itemType = 'ARTICLE'" + ORDER)
    Stream<Candidate> archiveCandidates();

    String SAVED = " from ContentItem c where c.available = true and c.platform = 'NEWS' and exists (select 1 from UserItemState s where s.id.itemId = c.id and s.id.profileId = 1 and s.savedAt is not null)";
    @Query(value = "select c " + SAVED + ORDER, countQuery = "select count(c) " + SAVED)
    Page<ContentItem> saved(Pageable pageable);
}
