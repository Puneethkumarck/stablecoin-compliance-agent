# Only the operator reviews the shared library

Review status belongs to a Version in the shared Library, and only Reviewers acting for the Operator can change it. Their review counts for every Tenant. Tenant roles (Member, Admin) cannot review. This departs from PRD §3, where Admin includes every Reviewer permission and Reviewers are a tenant's senior compliance staff.

## Considered Options

- **Review status per tenant:** rejected. Every Version would be reviewed once per Tenant, and the same Citation would carry different labels for different customers.
- **Any tenant's review counts for all:** rejected. Tenant A would be vouching for text that Tenant B relies on, which is a liability the Operator should carry itself.

## Consequences

In stages 1 and 2 the Operator's compliance team is also the only Tenant, so the same people hold both kinds of role. The split only matters once there are several Tenants. A Reviewer is therefore an Operator-side role, not a fourth Tenant role, and a tenant Admin does not include review rights.
