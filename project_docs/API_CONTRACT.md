# API_CONTRACT — proposal
Android calls only the S AI gateway, not model Workers directly.
POST /v1/chat
Authorization: Bearer <Supabase access token>
Content-Type: application/json
Body example:
{"conversation_id":"uuid","model_key":"chat_primary","messages":[{"role":"user","content":"Hello"}]}
Response proposal:
{"request_id":"uuid","model_key":"chat_primary","model_id":"@cf/google/gemma-4-26b-a4b-it","output":{"type":"text","text":"Hello"}}
This is a future contract; current test Worker accepts a simpler prompt and is not production API.
