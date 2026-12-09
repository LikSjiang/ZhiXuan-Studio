-- E2E/演示种子：仅用于 e2e profile（scripts/dev-backend.ps1 -Profile e2e）。
-- 表结构由 Flyway 负责，这里只写入可重复的演示数据。
insert into workspace (id, owner_id, name, is_active)
select 'aaaaaaaa-0000-0000-0000-000000000001', id, '我的工作区', true
from author_account
where username = 'author'
on conflict (id) do nothing;

insert into book (id, workspace_id, title, status)
values
  ('11111111-1111-1111-1111-111111111111', 'aaaaaaaa-0000-0000-0000-000000000001', '鸣沙纪事', 'active'),
  ('33333333-3333-3333-3333-333333333333', 'aaaaaaaa-0000-0000-0000-000000000001', '北境旧案', 'active')
on conflict (id) do nothing;

insert into chapter (id, book_id, title, position, word_count, content_html)
values
  ('c0000001-0000-0000-0000-000000000001', '11111111-1111-1111-1111-111111111111', '第一章　风起鸣沙', 1, 2860, '<p>风从鸣沙口灌进来，吹得灯焰斜斜地倒向西边。</p>'),
  ('c0000001-0000-0000-0000-000000000002', '11111111-1111-1111-1111-111111111111', '第二章　玄桥', 2, 3120, '<p>玄桥横在两岸之间，像一道悬而未落的剑。</p>'),
  ('c0000001-0000-0000-0000-000000000003', '11111111-1111-1111-1111-111111111111', '第三章　玄桥试剑', 3, 2980, '<p>剑鸣先是细得像一根线，而后骤然绷紧。</p>'),
  ('c0000002-0000-0000-0000-000000000001', '33333333-3333-3333-3333-333333333333', '第一章　雪线', 1, 2100, '<p>北境的雪线今年退得早。</p>')
on conflict (id) do nothing;
