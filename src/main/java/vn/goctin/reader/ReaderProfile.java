package vn.goctin.reader;

import jakarta.persistence.*;

@Entity
@Table(name = "reader_profile")
public class ReaderProfile {
    public static final long LOCAL_ID = 1;
    @Id
    private Long id;
    private String name;
    protected ReaderProfile() {}
}
