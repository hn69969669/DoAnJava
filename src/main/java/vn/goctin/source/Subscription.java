package vn.goctin.source;

import jakarta.persistence.*;
import vn.goctin.reader.ReaderProfile;

@Entity
public class Subscription {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private ReaderProfile profile;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private SourceTarget source;
    protected Subscription() {}
    Subscription(ReaderProfile profile, SourceTarget source) {
        this.profile = profile;
        this.source = source;
    }
}
