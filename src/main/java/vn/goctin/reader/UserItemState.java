package vn.goctin.reader;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.Instant;

@Entity
@Table(name = "user_item_state")
class UserItemState {
    @Embeddable record Key(Long profileId, Long itemId) implements Serializable {}
    @EmbeddedId private Key id;
    private Instant readAt;
    private Instant savedAt;
    protected UserItemState() {}
}
