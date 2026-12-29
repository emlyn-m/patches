# emlyn's patches :)

## About

>[!NOTE]
> **[Morphe project](https://morphe.software)**

The easiest way to use these patches is to add them to Morphe Manager (**[click here](https://morphe.software/add-source?github=emlyn-m/patches)**, or manually by URL).

Alternatively, the patches can be applied on desktop (optionally using the [prebuilt releases](/releases)) and sideloaded to the destination device.

## Available Patches

<!-- PATCHES_START EXPANDED -->
> **[v1.2.0-dev.1](https://github.com/emlyn-m/patches/releases/tag/v1.2.0-dev.1)**&nbsp;&nbsp;•&nbsp;&nbsp;`dev`&nbsp;&nbsp;•&nbsp;&nbsp;6 patches total
<details open>
<summary>✦ X&nbsp;&nbsp;•&nbsp;&nbsp;5 patches</summary>
<br>

**Supported versions:**

| 12.35.0-prod.01 |
| :---: |

| Patch | Description 
|----------|----------------|
| [Bypass Age Verification](#bypass-age-verification) | Disable age verification requirement for sensitive media. |
| [Hide Ads](#hide-ads) | Removes promoted posts and image ads from timelines. |
| [Hide For You](#hide-for-you) | Hides the 'For You' feed. |
| [Hide Grok](#hide-grok) | Hides various Grok triggers. |
| [Manygram](#manygram) | Adds in-app AI detection,. |

</details>

<details open>
<summary>✦ Instagram&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported versions:**

| 454.0.0.54.77 |
| :---: |

| Patch | Description 
|----------|----------------|
| [Manygram](#manygram) | Adds in-app AI detection. |

</details>

<!-- PATCHES_END -->

## Manygram
Requires an API key for either [Pangram](https://www.pangram.com/solutions/api) or an external API compatible with theirs. 

## Formatting

Code is formatted with [Spotless](https://github.com/diffplug/spotless), set up to match the IDE:

- **Java**: Eclipse JDT formatter with `config/formatter/eclipse-java.xml`, which is the exact
  profile jdtls (Zed/VS Code Java) uses by default: Eclipse built-in, 4 spaces, 120 columns,
  `//` comments wrapped at 80.
- **Kotlin / `.gradle.kts`**: whitespace only (trailing whitespace, tabs, final newline).

A pre-commit hook formats **only the staged files** and re-stages them. Enable it once per clone:

```sh
git config core.hooksPath .githooks
```

Skip it for a single commit with `git commit --no-verify`. To check or format by hand, run
`./gradlew spotlessCheck` or `./gradlew spotlessApply`. Note that `spotlessApply` formats the
whole tree.

## License

This software is licensed under the [GNU General Public License v3.0](LICENSE).

This repository was derived from [MorpheApp/morphe-patches-template](https://github.com/MorpheApp/morphe-patches-template/commit/d4fa1045bf336c91b3e358a3b4a165395fc62229).
