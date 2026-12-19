package vn.goctin.reader;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.goctin.InvalidInputException;
import vn.goctin.ResourceNotFoundException;
import vn.goctin.content.ContentRepository;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class ItemStates {
    public record State(boolean read, boolean saved) {}
    private final ItemStateRepository repository;
    private final ReaderProfileRepository profiles;
    private final ContentRepository content;

    ItemStates(ItemStateRepository repository, ReaderProfileRepository profiles, ContentRepository content) {
        this.repository = repository;
        this.profiles = profiles;
        this.content = content;
    }

    public Map<Long, State> states(Collection<Long> ids) {
        return repository.findStates(ids);
    }

    @Transactional
    public void set(long id, String field, boolean value) {
        String col = switch (field) {
            case "read" -> "read_at";
            case "saved" -> "saved_at";
            default -> throw new InvalidInputException();
        };
        profiles.lockLocal();
        if (!content.existsById(id)) throw new ResourceNotFoundException();
        repository.setTimestamp(id, col, value ? OffsetDateTime.now(ZoneOffset.UTC) : null);
    }
}
