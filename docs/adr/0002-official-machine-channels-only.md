# Fetch only from official machine channels, and mark sites that forbid automation "not covered"

All ingestion is automatic; there are no manual uploads. We fetch from official APIs and bulk services first: EU Cellar (SPARQL plus content negotiation) instead of eur-lex.europa.eu, and the Federal Register API and govinfo instead of congress.gov. Both of those public websites block scripts. A browser-based fetcher is used only where a site's robots.txt and terms of use allow it, and that decision is recorded in code for each site. A site that forbids it is shown as **Not covered** and is not scraped against its terms. For sources that matter, the fallback is a **Licensed mirror**. A mirror qualifies only if it republishes the official text word for word, with no editorial content, and the regulator uses it or the licence permits this use. Each mirror is registered in code against the Official source it stands in for, and the source-address quality check accepts registered mirrors. Citations carry *"via licensed mirror of [official source]"*. A feed that adds commentary stays excluded ([0003](0003-primary-sources-only-with-authority-labels.md)).

## Considered Options

- Scraping the public websites: rejected. It is fragile and breaches their terms.
- Manual uploads by Reviewers: rejected. They break the "every Snapshot comes from an Official source" guarantee and don't scale to daily freshness.
