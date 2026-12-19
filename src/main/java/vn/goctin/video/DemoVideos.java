package vn.goctin.video;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.core.io.ClassPathResource;
import vn.goctin.video.youtube.YouTubeClient;

final class DemoVideos {
    static final String CHANNEL = "UC0000000000000000000000";

    private DemoVideos() {}

    static YouTubeClient.Snapshot load() throws IOException {
        var file=new ClassPathResource("demo/videos.tsv");
        var entries=new ArrayList<YouTubeClient.Video>();
        for (var line : file.getContentAsString(StandardCharsets.UTF_8).lines().toList()) {
            var row=line.split("\t",-1);
            entries.add(new YouTubeClient.Video(row[0],row[1],row[2],Instant.parse(row[3]),null,row[4],
                "https://news.example.org/video/"+row[0]));
        }
        return new YouTubeClient.Snapshot(CHANNEL,"Kênh mô phỏng Góc Tin",List.copyOf(entries),List.of());
    }
}
