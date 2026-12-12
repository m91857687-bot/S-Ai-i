# DATABASE_SCHEMA — proposal
profiles(id -> auth.users, display_name, avatar_url, timestamps)
conversations(id, owner_id, title, primary_model_key, archived, timestamps)
messages(id, conversation_id, owner_id, role, content, attachment_metadata, request_id, created_at)
website_projects(id, owner_id, name, metadata, storage_path, timestamps)
generated_images(id, owner_id, conversation_id, storage_path, prompt, model_key, created_at)
user_settings(owner_id, locale, theme, selected_model, updated_at)
model_usage(id, owner_id, model_key, request_id, usage_metadata, created_at)
All are proposals until migrations and RLS are implemented and tested.
