package qr.content;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** QR-39: public place pages and guest brand files must revalidate after a sold-out publish. */
@Component
public class PublicCacheFilter extends OncePerRequestFilter {
  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String path = request.getRequestURI();
    if (path.startsWith("/places/") || path.startsWith("/brands/")) {
      response.setHeader("Cache-Control", "no-cache");
    }
    chain.doFilter(request, response);
    if ((path.startsWith("/places/") || path.startsWith("/brands/")) && !response.isCommitted()) {
      response.setHeader("Cache-Control", "no-cache");
    }
  }
}
