# Releasing

A version tag releases Creative Discovery. `.github/workflows/release.yml` calls the shared release workflow in [mod-workflows](https://github.com/WBMJunior-Minecraft/mod-workflows), which waits for the Build workflow on that commit to pass, takes the jars it made, creates a GitHub release and uploads each jar to Modrinth as its own version. Merging never releases anything.

## The Modrinth project and token

1. The Modrinth project `creative-discovery` exists. The workflow uploads versions to it, but never changes its page. The page's text and fields are kept in [MODRINTH.md](MODRINTH.md). While the project is still a draft, submit it for review once the first tag has uploaded its jars, because Modrinth only reviews a project that has a version.
2. The `MODRINTH_TOKEN` secret is set once for the whole WBMJunior-Minecraft organization, with the **Create versions**, **Read projects** and **Read versions** scopes. On GitHub's free plan only public repos can read it, so a private repo has to be made public first or get its own copy:

   ```
   gh secret set MODRINTH_TOKEN -R WBMJunior-Minecraft/creative-discovery
   ```

Without the token, a tag still makes the GitHub release, and the Modrinth step only lists what it would upload. To pause uploads, add the Actions variable `MODRINTH_PUBLISH` with the value `false`.

## Each release

1. Set `version=` in `gradle.properties` and add a `## <version>` section at the top of [CHANGELOG.md](CHANGELOG.md). That section becomes the release notes.
2. Update [README.md](README.md) and [MODRINTH.md](MODRINTH.md) if anything they say has changed.
3. Merge to `main`, then tag its newest commit:

   ```
   gh api repos/WBMJunior-Minecraft/creative-discovery/git/refs -f ref=refs/tags/v<version> -f sha="$(gh api repos/WBMJunior-Minecraft/creative-discovery/commits/main --jq .sha)"
   ```

4. If MODRINTH.md changed, paste it into the project's Description on Modrinth.

The run takes 8 jars, Fabric and NeoForge for each 26.x line, and each becomes its own Modrinth version, like `<version>+26.4-fabric`. The 26.1 jars are listed for 26.1, 26.1.1 and 26.1.2, and the 26.4 jars for 26.4 and 26.4.1. Versions already on Modrinth are skipped, so a failed run can be re-run. A tag like `v<version>-beta.1` goes out as beta on Modrinth and as a pre-release on GitHub, when `version=` says the same.

Fabric versions list Fabric API as required.

## The 1.21.1 branch

The branch `1.21.1` builds Creative Discovery for Minecraft 1.21.1, and `main` builds 26.x. The two are too far apart to build from the same code, so changes are brought over by hand or with `git cherry-pick`, and both keep the same `version=`.

Release it after `main`'s release, with the same version and `+1.21.1`:

```
gh api repos/WBMJunior-Minecraft/creative-discovery/git/refs -f ref=refs/tags/v<version>+1.21.1 -f sha="$(gh api repos/WBMJunior-Minecraft/creative-discovery/commits/1.21.1 --jq .sha)"
```

Its 2 jars join the `v<version>` GitHub release and go to Modrinth as `<version>+1.21.1-fabric` and `<version>+1.21.1-neoforge`, listed for 1.21.1 only.

## Adding a Minecraft version

Add `versions/<mc>.properties` and the version to the matrix in `build.yml`, then raise `expected_jars` in `release.yml` by 2.
