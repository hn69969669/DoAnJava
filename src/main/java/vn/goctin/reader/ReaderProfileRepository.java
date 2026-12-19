package vn.goctin.reader;

import jakarta.persistence.EntityManager;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class ReaderProfileRepository {
    private final JdbcClient jdbc;
    private final EntityManager entities;

    ReaderProfileRepository(JdbcClient jdbc, EntityManager entities) {
        this.jdbc = jdbc;
        this.entities = entities;
    }

    public void lockLocal() {
        jdbc.sql("select id from reader_profile where id=:id for update")
            .param("id", ReaderProfile.LOCAL_ID).query(Long.class).single();
    }

    public ReaderProfile localReference() {
        return entities.getReference(ReaderProfile.class, ReaderProfile.LOCAL_ID);
    }
}
