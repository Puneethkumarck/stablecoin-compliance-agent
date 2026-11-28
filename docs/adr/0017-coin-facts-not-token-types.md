# Profiles hold neutral coin facts; token classifications are worked out for each jurisdiction

A Tenant profile lists each of the Tenant's Coins by law-neutral Coin facts (reference currency or basket, what backs it, whether it is algorithmic), not by legal category. The system works out each Coin's Token classification for every Jurisdiction (EMT or ART in the EU, payment stablecoin in the US, FRVA under VARA, and so on). That classification is shown among the Assumptions, where the user can correct it with one click. This replaces the PRD's EU-only "EMT or ART" token type.

## Considered Options

- **Classification entered per jurisdiction:** rejected. A user who doesn't know the right category can't fill it in, and every new Jurisdiction would mean updating every Profile.

## Consequences

Each Jurisdiction needs classification rules that map Coin facts to its categories, and they must be maintained as the law changes. Where the classification is itself the legal question (for example a borderline ART), the derived classification is only an Assumption. The Answer should treat it as something to check, not as given.

Business activities are recorded against each Coin, not against the Tenant as a whole ("issuer of our EUR coin; custodian of USDC"). Third-party coins the Tenant deals in are Coins in the Profile too. Without this, a Tenant that both issues and holds coins in custody would get Assumptions that pair the wrong obligations with the wrong coin.
