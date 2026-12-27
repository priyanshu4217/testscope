#!/usr/bin/env bash
# Shows the result of "testscope run": on the workflow page, on the pull request and on a TestScope server.
# A problem here is only a warning, because the tests themselves have already passed or failed.
set -u
if [ ! -f "$REPORT.md" ]; then
  echo "::warning::TestScope wrote no report, so the build probably failed before the tests."
  exit 0
fi
cat "$REPORT.md" >> "$GITHUB_STEP_SUMMARY"

if [ -n "$PULL_REQUEST" ]; then
  comments="repos/$GITHUB_REPOSITORY/issues/$PULL_REQUEST/comments"
  old=$(gh api "$comments" --paginate --jq '.[] | select(.body | startswith("<!-- testscope -->")) | .id' | head -n 1)
  if [ -n "$old" ]; then
    gh api --silent --method PATCH "repos/$GITHUB_REPOSITORY/issues/comments/$old" -F "body=@$REPORT.md"
  else
    gh api --silent "$comments" -F "body=@$REPORT.md"
  fi || echo "::warning::Couldn't comment on the pull request. The job needs 'pull-requests: write'."
fi

if [ -n "$SERVER_URL" ]; then
  curl --silent --show-error --fail --max-time 30 --output /dev/null \
    --header "Authorization: Bearer $SERVER_TOKEN" --header "Content-Type: application/json" \
    --data-binary "@$REPORT.json" "${SERVER_URL%/}/api/runs" \
    || echo "::warning::Couldn't send the result to the TestScope server."
fi
exit 0
