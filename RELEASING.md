# Releasing

Releases are built and published by `.github/workflows/release.yml`, which calls the
shared release workflow in [WBMJunior-Minecraft/mod-workflows](https://github.com/WBMJunior-Minecraft/mod-workflows).

## Once: the Modrinth project and token

1. The Modrinth project `creative-discovery` has to exist before the first release. The
   workflow uploads versions to it; it doesn't create the project or write its description.
   The description is kept in [MODRINTH.md](MODRINTH.md).
2. The `MODRINTH_TOKEN` secret (a Modrinth token with the **Create versions** scope) is set
   once for the whole WBMJunior-Minecraft organization, so this repo needs nothing added.

Without the token, releases still get built and attached to a GitHub release, and the
Modrinth step only does a dry run that lists what it would upload. To pause uploads, add
the Actions variable `MODRINTH_PUBLISH` with the value `false`.

## The 1.21.1 branch

This branch, `1.21.1`, builds Creative Discovery for Minecraft 1.21.1 on Fabric and NeoForge.
`main` builds 26.x. The game's code is too far apart to build both from one place, so changes
made on `main` are brought here by hand or with `git cherry-pick`, and both keep the same `version=`.

Release it after `main`'s release, with a tag that adds `+1.21.1`:

```
gh api -X POST repos/WBMJunior-Minecraft/creative-discovery/git/refs -f ref=refs/tags/v1.0.2+1.21.1 -f sha="$(gh api repos/WBMJunior-Minecraft/creative-discovery/commits/1.21.1 --jq .sha)"
```

The workflow waits for the Build workflow on that commit to pass (it runs the play test on both
loaders and joins a server with a real client), then adds the 2 jars to the `v1.0.2` GitHub
release and uploads them to Modrinth as `1.0.2+1.21.1-fabric` and `1.0.2+1.21.1-neoforge`, listed
for 1.21.1 only. Versions already on Modrinth are skipped, so a failed run can be re-run.
