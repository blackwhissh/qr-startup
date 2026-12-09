package qr.analytics;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BusinessStore {
  private final CompanyRepository companies;
  private final AccountRepository accounts;

  public BusinessStore(CompanyRepository companies, AccountRepository accounts) {
    this.companies = companies;
    this.accounts = accounts;
  }

  @Transactional
  public void save(String slug, BusinessService.Draft draft, String passwordHash) {
    long companyId = companies.insert(slug, draft.name(), draft.kindId(), "Europe/Berlin", "de");
    accounts.insertOwner(draft.email(), passwordHash, companyId);
  }
}
