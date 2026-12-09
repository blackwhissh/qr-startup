package qr.analytics;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class BusinessPageController {
  @GetMapping({"/business", "/business/"})
  public String business() {
    return "forward:/business/index.html";
  }

  @GetMapping({"/business/en", "/business/en/"})
  public String businessEnglish() {
    return "forward:/business/en/index.html";
  }
}
