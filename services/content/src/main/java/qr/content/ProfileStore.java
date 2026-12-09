package qr.content;

import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

@Service
public class ProfileStore {
  private static final Logger log = LoggerFactory.getLogger(ProfileStore.class);
  private final BrandPublisher publisher;
  private final CompanyRepository companies;
  private final JsonMapper mapper = JsonMapper.builder().build();

  public ProfileStore(BrandPublisher publisher, CompanyRepository companies) {
    this.publisher = publisher;
    this.companies = companies;
  }

  public BrandProfile load(String slug) {
    if (!publisher.exists(slug)) throw new BusinessService.ManageException("This business has no page to edit yet.");
    try {
      return mapper.readValue(publisher.readProfile(slug), BrandProfile.class);
    } catch (IOException | RuntimeException error) {
      log.warn("Could not read brand {}", slug, error);
      throw new BusinessService.ManageException("The page file could not be read.");
    }
  }

  public String save(String slug, BrandProfile profile) {
    Company company = companies.findBySlug(slug).orElseThrow(() -> new BusinessService.ManageException("Unknown business."));
    try {
      publisher.applyProfile(slug, mapper.writeValueAsString(profile));
    } catch (IOException | RuntimeException error) {
      log.warn("Could not update brand {}", slug, error);
      throw new BusinessService.ManageException("The details could not be saved.");
    }
    if (!company.name().equals(profile.name())) companies.rename(company.id(), profile.name());
    return publisher.rebuild("Saved the details, but the public page was not rebuilt.");
  }
}
