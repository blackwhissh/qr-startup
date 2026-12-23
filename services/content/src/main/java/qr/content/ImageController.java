package qr.content;

import java.io.IOException;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class ImageController {
  private final ImageStore images;
  private final CompanyRepository companies;

  public ImageController(ImageStore images, CompanyRepository companies) {
    this.images = images;
    this.companies = companies;
  }

  @PostMapping("/internal/images/{slug}")
  public ResponseEntity<?> upload(
      @PathVariable String slug, @RequestParam("file") MultipartFile file, @RequestParam("alt") String alt)
      throws IOException {
    if (companies.findBySlug(slug).isEmpty()) {
      return ResponseEntity.notFound().build();
    }
    try {
      ImageStore.Stored stored =
          images.save(slug, file.getOriginalFilename(), file.getContentType(), alt, file.getBytes());
      return ResponseEntity.ok(stored);
    } catch (IllegalArgumentException rejected) {
      return ResponseEntity.badRequest().body(rejected.getMessage());
    }
  }

  @GetMapping("/media/{slug}/{id}")
  public ResponseEntity<byte[]> photo(@PathVariable String slug, @PathVariable String id) throws IOException {
    byte[] bytes = images.bytes(slug, id);
    if (bytes == null) {
      return ResponseEntity.notFound().build();
    }
    return ResponseEntity.ok()
        .contentType(MediaType.IMAGE_JPEG)
        .cacheControl(CacheControl.noCache())
        .body(bytes);
  }
}
