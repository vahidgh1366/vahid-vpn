# Codex for Open Source — eligibility & activity checklist

Preparation notes for applying to OpenAI's **Codex for Open Source** program
(form: openai.com/form/codex-for-oss). Checked 2026-12-22 against the program
page/form summaries. **Nothing has been submitted**; account details (ChatGPT
email, OpenAI Organization ID) are entered by the maintainer only, at submit
time, and never committed here.

## What the program offers / looks for

- Selected maintainers may receive 6 months of ChatGPT Pro (with Codex), API
  credits for maintainer automation/release workflows/core OSS work, and
  conditional Codex Security access (only for repositories you own, maintain
  or are authorised to administer).
- Applicants: primary or core maintainers of a **public** repository (you may
  also nominate another maintainer). Rolling review, notified by email;
  submission does not guarantee selection.
- Signals reviewed: repository usage, ecosystem importance, evidence of
  active maintenance (pull-request review, issue triage, release management)
  and your role/permissions. **No official star/download cutoff is
  published**; projects that do not neatly fit may still apply and explain
  their ecosystem role. (Secondary blogs quoting a fixed star threshold are
  not an official rule.)
- Form fields: name, email linked to the ChatGPT account, public GitHub
  profile URL, public repository URL, role (primary/core maintainer),
  why the repository qualifies (≤500 chars — stars, monthly downloads,
  ecosystem importance), benefit interests, OpenAI Organization ID, how API
  credits would be used (≤500 chars), optional context. Submitting accepts
  the program terms (benefits personal/non-transferable; OpenAI may verify
  identity/repository control).

## This repository against the signals

- [x] Public repository, GPL-3.0-or-later, full Android + desktop source
- [x] README EN + FA with downloads, build instructions, credits, honest gaps
- [x] CONTRIBUTING / SECURITY / CODE_OF_CONDUCT, issue + PR templates
- [x] CI on push/PR (Android unit tests, desktop typecheck + selftest)
- [x] Tagged releases with assets + SHA256SUMS (v0.10.0, v0.12.2, v0.12.9…)
- [x] Active maintenance evidence: frequent releases, PattNG v2.4.7-P84
      alignment, fixes driven by real-device testing
- [ ] Fill in real numbers at apply time: stars, release download counts
      (GitHub release asset counts), Telegram/YouTube audience — do not
      invent figures
- [ ] Maintainer confirms: public GitHub profile, ChatGPT-account email,
      OpenAI Organization ID, primary-maintainer role

## Draft answers (≤500 chars each — edit with real numbers)

**Why does this repository qualify?**
"Vahid VPN Bridge is a GPL open-source anti-censorship client (Android/TV,
Windows, Linux) used against heavy filtering: free services, Xray/sing-box
configs and a Proxy Chain mode, PattNG-aligned editors. Public source,
tagged releases with checksums, CI, bilingual docs, active maintenance
driven by real-device tests. [Add: stars/downloads at apply time.]"

**How would API credits be used?**
"Maintainer automation only: PR review and issue triage (FA/EN), release
notes and checksum/asset verification, regression-test generation for
config parsers/migrations, and security review of this repository.
No end-user traffic, no resale."

**Codex Security justification (if requested):**
"VPN client handling credentials, subscriptions and tunnel cores; security
review of this repository only, which I own and maintain."

## Activity checklist before/after applying

- [ ] Keep releases tagged from `main`, notes bilingual, SHA256SUMS attached
- [ ] Triage issues with labels; close duplicates with a pointer, redact any
      leaked config/token immediately
- [ ] Review PRs in the open; CI must pass (Android tests, desktop
      typecheck/selftest)
- [ ] Dependabot PRs reviewed, not auto-merged blindly (cores are pinned and
      hash-checked on purpose)
- [ ] Changelog/release notes updated per release; honest gaps kept honest
- [ ] No secrets in repo/history (panel address, identity, tokens, keystore)
