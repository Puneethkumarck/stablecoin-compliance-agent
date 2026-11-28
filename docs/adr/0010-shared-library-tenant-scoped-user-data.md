# One shared library; user data is scoped to a tenant from day one

The Library is a single store shared by all Tenants, because the law is the same for everyone. Questions, Answer records and Profiles carry a Tenant from the first release, even though stage 1 has only one Tenant. Adding tenant scoping to permanent, immutable Answer records later would mean rewriting audit data, which is exactly what those records exist to prevent.
