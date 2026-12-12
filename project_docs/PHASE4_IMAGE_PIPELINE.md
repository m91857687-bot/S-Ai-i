# Phase 4 — Image generation and understanding

## Implemented in this increment
- Compose image tools screen.
- Prompt field and image-generation action placeholder that reports the endpoint is not connected.
- Android image picker and selected-URI state.
- Analyze action reports honestly that the vision Worker is not connected.

## Required behavior
- Image generation uses the dedicated image-generation slot only after a free-eligible model and Worker are verified and approved.
- Image understanding uses the dedicated vision slot.
- For an image attached inside an existing chat, keep `conversation.primary_model_id` unchanged. Send the image to vision as a helper, then pass the returned analysis and original conversation context to the primary chat model. Persist both the attachment reference and helper provenance under the same conversation.

## Pending
- Upload/storage policy, MIME and byte-size validation, image compression/resizing, signed URL lifecycle, retention/deletion.
- Real image generation and vision POST contracts, worker authentication and response parsing.
- Chat composer image attachment flow and orchestration integration.
- Generated image rendering, save/share actions and metadata persistence.
- Never fabricate an image or vision result when endpoints are unavailable.
