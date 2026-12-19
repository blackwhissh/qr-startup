package qr.desk;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class TeamController {
  private final ManageAuth auth;
  private final AccessPolicy access;
  private final TeamService team;

  public TeamController(ManageAuth auth, AccessPolicy access, TeamService team) {
    this.auth = auth;
    this.access = access;
    this.team = team;
  }

  @GetMapping("/manage/team")
  public ResponseEntity<String> team(
      HttpServletRequest request, @RequestParam(required = false) String slug, @RequestParam(required = false) String error) {
    Account account = auth.current(request);
    if (account == null) return redirect("/manage");
    String chosen = scope(account, slug);
    if (chosen.isEmpty()) return ResponseEntity.status(403).build();
    try {
      return page(ManagePages.team(auth.csrf(request), chosen, team.members(account, chosen), "", error));
    } catch (BusinessService.ManageException denied) {
      return ResponseEntity.status(403).build();
    }
  }

  @PostMapping("/manage/team/invite")
  public ResponseEntity<String> invite(
      HttpServletRequest request,
      @RequestParam String slug,
      @RequestParam String email,
      @RequestParam String role) {
    Account account = auth.current(request);
    if (account == null) return redirect("/manage");
    if (!auth.csrfOk(request)) return redirect("/manage/team?slug=" + slug + "&error=expired");
    try {
      String token = team.invite(account, slug, email, role);
      String link = "/manage/invite?token=" + token;
      return page(ManagePages.team(auth.csrf(request), slug, team.members(account, slug), link, ""));
    } catch (BusinessService.ManageException failed) {
      return page(ManagePages.team(auth.csrf(request), slug, team.members(account, slug), "", failed.getMessage()));
    }
  }

  @PostMapping("/manage/team/remove")
  public ResponseEntity<String> remove(
      HttpServletRequest request, @RequestParam String slug, @RequestParam long accountId) {
    Account account = auth.current(request);
    if (account == null) return redirect("/manage");
    if (!auth.csrfOk(request)) return redirect("/manage/team?slug=" + slug);
    try {
      team.remove(account, slug, accountId);
      return redirect("/manage/team?slug=" + slug);
    } catch (BusinessService.ManageException failed) {
      return page(ManagePages.team(auth.csrf(request), slug, team.members(account, slug), "", failed.getMessage()));
    }
  }

  @GetMapping("/manage/invite")
  public ResponseEntity<String> inviteForm(HttpServletRequest request, @RequestParam(required = false) String token) {
    try {
      team.peek(token);
      return page(ManagePages.invite(auth.csrf(request), token, ""));
    } catch (BusinessService.ManageException failed) {
      return page(ManagePages.invite(auth.csrf(request), "", failed.getMessage()));
    }
  }

  @PostMapping("/manage/invite")
  public ResponseEntity<String> accept(
      HttpServletRequest request, @RequestParam String token, @RequestParam String password) {
    if (!auth.csrfOk(request)) {
      return page(ManagePages.invite(auth.csrf(request), token, "The form expired. Try again."));
    }
    try {
      team.accept(token, password);
      return redirect("/manage");
    } catch (BusinessService.ManageException failed) {
      return page(ManagePages.invite(auth.csrf(request), token, failed.getMessage()));
    }
  }

  private String scope(Account account, String slug) {
    if (account.operator()) return slug == null ? "" : slug.trim();
    String chosen = slug == null || slug.isBlank() ? access.primarySlug(account) : slug.trim();
    return chosen;
  }

  private static ResponseEntity<String> page(String html) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .contentType(MediaType.TEXT_HTML)
        .body(html);
  }

  private static ResponseEntity<String> redirect(String location) {
    return ResponseEntity.status(303).header("Location", location).cacheControl(CacheControl.noStore()).build();
  }
}
