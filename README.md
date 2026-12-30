# Nex RPGLE-MA

English · [简体中文](README.zh-CN.md)

Nex RPGLE-MA helps teams review IBM i applications before migration. Import a source version, run static analysis and follow program calls, file references and field evidence back to the original lines. Reviewers can record decisions on rules and risks, plan migration work and export Markdown or HTML reports.

## Scope

The Java backend and Vue workbench support tenant-scoped projects, versioned source import, analysis tasks and dependency queries. The parser covers selected RPGLE, SQLRPGLE, CL, COPY and DDS structures. Dynamic targets and incomplete input may remain unresolved. Static analysis does not establish runtime behavior or generate a business-equivalent replacement system. Optional AI review is off by default.

## Build the application

This source distribution requires separately provisioned Nex Platform 1.1.0 Maven packages and MySQL assets. It includes 19 application migrations and no platform seed data, credentials, binaries or deployment records.

With Node.js 22 or later and pnpm 10, run these commands in the frontend directory.

```sh
pnpm install --frozen-lockfile
node tests/login-cache.mjs
pnpm ts:check
pnpm build:prod
```

For the backend use Java 21 and Maven. Set NEX_MAVEN_LOCAL_REPOSITORY to an absolute cache path. Supply NEX_PACKAGES_USERNAME and NEX_PACKAGES_TOKEN through your local environment if the package registry requires authentication. Use read-only package access. Run from the repository root.

```sh
mvn -B -ntp -s .build/maven-settings.xml -f backend/pom.xml verify
python scripts/check-platform-boundary.py --root .
```

## Database and runtime

Obtain approved platform assets separately and place them locally under database/platform/1.1.0/ with the manifest and checksums. The following checks require these files and fail if they are missing. The folder is ignored by Git.

```sh
python scripts/check-template-state.py --root . --mode generated
python scripts/check-database-assets.py --root . --format paths
```

Review the ordered SQL list before applying it to an empty dedicated database. For existing installations use the appropriate upgrade path. Configure MySQL, Redis and persistent storage per environment. See [.env.example](.env.example) and [deployment configuration](deploy/config/application-deploy.yaml). Keep credentials out of browser settings and source control. Configure the monitoring URL only for a trusted service.

The UI retains the [upstream license](frontend/LICENSE) and [attribution](frontend/README.md).
