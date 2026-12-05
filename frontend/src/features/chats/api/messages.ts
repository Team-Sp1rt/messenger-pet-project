import { apiFetch } from '../../../shared/api/Client'
import type { GetChatMessagesResponse } from '../typesWs'
import type { CheckLinkPayload, CheckLinkResponseDto } from "../types.ts";

export function getChatMessagesRequest(chatId: number, beforeMessageId?: number, limit = 30) {
    const params = new URLSearchParams({ limit: String(limit) });

    if (beforeMessageId !== undefined) {
        params.set('beforeMessageId', String(beforeMessageId));
    }

    return apiFetch<GetChatMessagesResponse>(`/chats/${chatId}/messages?${params.toString()}`);
}

export function checkLinkRequest(payload: CheckLinkPayload) {
    return apiFetch<CheckLinkResponseDto>('/links/check', {
        method: 'POST',
        body: JSON.stringify(payload),
    });
}
