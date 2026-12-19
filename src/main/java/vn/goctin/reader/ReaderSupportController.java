package vn.goctin.reader;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
class ReaderSupportController {
    @GetMapping("/lich-su")
    String history() {
        return "history/history";
    }

    @GetMapping("/huong-dan")
    String help() {
        return "help/help";
    }
}
