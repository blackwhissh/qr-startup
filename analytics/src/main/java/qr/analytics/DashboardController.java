package qr.analytics;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class DashboardController {
  @GetMapping("/analytics")
  public String analytics() {
    return "forward:/desk/index.html";
  }
}
