create table run (
    id             bigint generated always as identity primary key,
    project        text             not null,
    commit_id      text             not null,
    branch         text             not null,
    title          text             not null,
    started_at     timestamptz      not null,
    mode           text             not null check (mode in ('SELECT', 'SHADOW')),
    seconds        double precision not null,
    run_everything text[]           not null, -- why the full suite ran; empty if tests were selected
    total          int              not null,
    selected       int              not null,
    failed         int              not null,
    missed         int              not null  -- failed, but would have been skipped (only known in shadow mode)
);
create index run_by_project on run (project, started_at desc);

create table changed_class (
    run_id bigint not null references run on delete cascade,
    name   text   not null,
    change text   not null,
    primary key (run_id, name)
);

create table test_result (
    run_id   bigint           not null references run on delete cascade,
    name     text             not null,
    selected boolean          not null,
    reason   text             not null,
    path     text[]           not null, -- how the test reaches the first changed class
    outcome  text             not null check (outcome in ('PASSED', 'FAILED', 'SKIPPED')),
    seconds  double precision not null,
    primary key (run_id, name)
);
