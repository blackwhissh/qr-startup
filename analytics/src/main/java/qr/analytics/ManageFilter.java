package qr.analytics;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ManageFilter extends OncePerRequestFilter {
  private final ManageAuth auth;

  public ManageFilter(ManageAuth auth) {
    this.auth = auth;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String path = path(request);
    if (!protectedPath(path)) {
      chain.doFilter(request, response);
      return;
    }
    Account account = auth.current(request);
    if (account == null) {
      deny(request, response, path);
      return;
    }
    if (!account.operator() && forbiddenToOwner(request, path, account)) {
      response.sendError(HttpServletResponse.SC_FORBIDDEN);
      return;
    }
    chain.doFilter(request, response);
  }

  private static boolean protectedPath(String path) {
    if (path.equals("/manage/login")) return false;
    if (path.equals("/manage") || path.startsWith("/manage/")) return true;
    if (path.equals("/analytics") || path.startsWith("/desk")) return true;
    if (path.equals("/api/companies") || path.startsWith("/api/analytics") || path.startsWith("/api/reviews")) {
      return true;
    }
    return false;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    String path = path(request);
    return path.equals("/manage") && "GET".equalsIgnoreCase(request.getMethod());
  }

  private static boolean forbiddenToOwner(HttpServletRequest request, String path, Account account) {
    if ("POST".equalsIgnoreCase(request.getMethod())
        && (path.equals("/manage/businesses") || path.equals("/manage/password") || path.equals("/api/reviews/sync"))) {
      return true;
    }
    String company = request.getParameter("company");
    if (company != null && !company.equals(account.companySlug())) return true;
    String slug = request.getParameter("slug");
    if (slug != null && !slug.equals(account.companySlug())) return true;
    return false;
  }

  private static void deny(HttpServletRequest request, HttpServletResponse response, String path) throws IOException {
    if (path.startsWith("/api/")) {
      response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
      response.setContentType("application/json");
      response.getWriter().write("{\"message\":\"Sign in required. Open Management and sign in, then return here.\"}");
      return;
    }
    response.sendRedirect(request.getContextPath() + "/manage");
  }

  private static String path(HttpServletRequest request) {
    String uri = request.getRequestURI();
    String context = request.getContextPath();
    if (context != null && !context.isEmpty() && uri.startsWith(context)) uri = uri.substring(context.length());
    return uri;
  }
}
