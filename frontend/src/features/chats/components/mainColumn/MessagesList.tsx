import type { ChatMessageUI } from '../../types'
import styles from '../../styles/ChatWindow.module.scss'
import React, { useEffect, useLayoutEffect, useRef, useState } from 'react'
import ContextMenu, { type ContextMenuItem } from './ContextMenu'
import { Copy, Pencil, Trash2 } from 'lucide-react';
import DeleteMessageModal from './DeleteMessagesModal';
import Linkify from "linkify-react";
import { checkLinkRequest } from "../../api/messages.ts";

interface MessagesListProps {
    chatId: string,
    messages: ChatMessageUI[],
    hasMore: boolean,
    isLoadingOlder: boolean,
    onLoadMore: () => void | Promise<void>,
    onEditMessage: (message: ChatMessageUI) => void,
    onDeleteMessage: (messageId: string) => void,
}

const BOTTOM_THRESHOLD_PX = 120;

function MessagesList({ chatId, messages, hasMore, isLoadingOlder, onLoadMore, onEditMessage, onDeleteMessage }: MessagesListProps) {
    const scrollContainerRef = useRef<HTMLDivElement>(null);
    const sentinelRef = useRef<HTMLDivElement>(null);
    const prevChatIdRef = useRef<string | null>(chatId);
    const isLoadingRef = useRef(false);
    const hasInitiallyScrolledRef = useRef(false);

    const prevMessagesLengthRef = useRef(0);
    const prevLastMessageIdRef = useRef<string | null>(null);
    const wasNearBottomRef = useRef(true);

    const [deleteMessageId, setDeleteMessageId] = useState<string | null>(null);
    const [contextMenu, setContextMenu] = useState<{ x: number; y: number; message: ChatMessageUI } | null>(null);

    useEffect(() => {
        if (chatId === prevChatIdRef.current) return;
        prevChatIdRef.current = chatId;
        isLoadingRef.current = false;
        hasInitiallyScrolledRef.current = false;
        prevMessagesLengthRef.current = 0;
        prevLastMessageIdRef.current = null;
        wasNearBottomRef.current = true;
        setContextMenu(null);
    }, [chatId]);

    if (scrollContainerRef.current) {
        const el = scrollContainerRef.current;
        wasNearBottomRef.current =
            el.scrollHeight - el.scrollTop - el.clientHeight < BOTTOM_THRESHOLD_PX;
    }

    useLayoutEffect(() => {
        const el = scrollContainerRef.current;
        if (!el) return;

        if (!hasInitiallyScrolledRef.current) {
            if (messages.length === 0) return;
            el.scrollTop = el.scrollHeight;
            hasInitiallyScrolledRef.current = true;
            prevMessagesLengthRef.current = messages.length;
            prevLastMessageIdRef.current = messages[messages.length - 1]?.id ?? null;
            return;
        }

        const lastMessage = messages[messages.length - 1];
        const isAppendedAtEnd =
            messages.length > prevMessagesLengthRef.current &&
            lastMessage?.id !== prevLastMessageIdRef.current;

        if (isAppendedAtEnd) {
            if (lastMessage?.isOwn || wasNearBottomRef.current) {
                el.scrollTop = el.scrollHeight;
            }
        }

        prevMessagesLengthRef.current = messages.length;
        prevLastMessageIdRef.current = lastMessage?.id ?? null;
    }, [messages]);

    useEffect(() => {
        const sentinel = sentinelRef.current;
        const root = scrollContainerRef.current;
        if (!sentinel || !root || !hasMore) return;

        const observer = new IntersectionObserver(
            (entries) => {
                if (!entries[0].isIntersecting) return;
                if (isLoadingRef.current || isLoadingOlder) return;
                if (!hasInitiallyScrolledRef.current) return;
                isLoadingRef.current = true;

                const container = scrollContainerRef.current;
                if (!container) return;

                const scrollHeightBefore = container.scrollHeight;
                const scrollTopBefore = container.scrollTop;

                Promise.resolve(onLoadMore()).then(() => {
                    requestAnimationFrame(() => {
                        const c = scrollContainerRef.current;
                        if (!c) return;
                        const scrollHeightAfter = c.scrollHeight;
                        c.scrollTop = scrollTopBefore + (scrollHeightAfter - scrollHeightBefore);
                        isLoadingRef.current = false;
                        prevMessagesLengthRef.current = messagesRefLenSafe();
                    });
                });

                function messagesRefLenSafe() {
                    return scrollContainerRef.current
                        ? Array.from(scrollContainerRef.current.querySelectorAll('[data-message-id]')).length
                        : prevMessagesLengthRef.current;
                }
            },
            { root, rootMargin: '400px 0px 0px 0px', threshold: 0 }
        )

        observer.observe(sentinel);
        return () => observer.disconnect();
    }, [hasMore, isLoadingOlder, onLoadMore, chatId]);

    const handleContextMenu = (e: React.MouseEvent, message: ChatMessageUI) => {
        e.preventDefault();
        setContextMenu({ x: e.clientX, y: e.clientY, message });
    };

    const handleLinkClick = async (e: React.MouseEvent<HTMLAnchorElement>, href: string) => {
        e.preventDefault();

        const result = await checkLinkRequest({ url: href }).catch(() => null);

        if (!result) {
            const proceedAnyway = window.confirm(
                'Не удалось проверить ссылку. Открыть всё равно?'
            );
            if (proceedAnyway) {
                window.open(href, '_blank', 'noopener,noreferrer');
            }
            return;
        }

        if (result.status === 'THREAT_FOUND') {
            const proceed = window.confirm(
                `Внимание! Ссылка может быть опасна (${result.threatTypes.join(', ')}). Всё равно перейти?`
            );
            if (!proceed) return;
        }

        window.open(href, '_blank', 'noopener,noreferrer');
    };

    const buildMenuItems = (message: ChatMessageUI): ContextMenuItem[] => {
        const items: ContextMenuItem[] = [];

        if (message.isOwn) {
            items.push({
                key: 'edit',
                label: 'Изменить',
                icon: <Pencil />,
                onClick: () => onEditMessage(message),
            });
        }

        items.push(
            {
                key: 'copy',
                label: 'Копировать текст',
                icon: <Copy />,
                onClick: () => { navigator.clipboard.writeText(message.content); },
            }
        );

        if (message.isOwn) {
            items.push({
                key: 'delete',
                label: 'Удалить',
                danger: true,
                icon: <Trash2 />,
                onClick: () => setDeleteMessageId(message.id),
            });
        }

        return items;
    };

    return (
        <div className={styles.messagesAreaWrapper} ref={scrollContainerRef}>
            <div className={styles.messagesArea}>
                {hasMore && <div ref={sentinelRef} style={{ height: 1 }} />}
                {isLoadingOlder && (
                    <div className={styles.messageRow}>
                        <span>Загрузка истории…</span>
                    </div>
                )}
                {messages.map((message) => (
                    <div
                        key={message.id}
                        data-message-id={message.id}
                        className={`${styles.messageRow} ${message.isOwn ? styles.own : styles.other}`}
                        onContextMenu={(e) => handleContextMenu(e, message)}
                    >
                        <div className={`${styles.bubble} ${message.isOwn ? styles.bubbleOwn : styles.bubbleOther}`}>
                            <Linkify options={
                                {
                                    target: '_blank',
                                    rel: 'noopener noreferrer',
                                    className: message.isOwn ? styles.linkOwn : styles.linkOther,
                                    attributes: {
                                        onClick: (e: React.MouseEvent<HTMLAnchorElement>) => {
                                            const href = (e.target as HTMLAnchorElement).href;
                                            handleLinkClick(e, href).then();
                                        }
                                    }
                                }
                            }>
                                {message.content}
                            </Linkify>
                            <span className={styles.bubbleTime}>{message.time}</span>
                        </div>
                    </div>
                ))}
            </div>

            {contextMenu && (
                <ContextMenu
                    x={contextMenu.x}
                    y={contextMenu.y}
                    items={buildMenuItems(contextMenu.message)}
                    onClose={() => setContextMenu(null)}
                />
            )}

            {deleteMessageId && (
                <DeleteMessageModal
                    onCancel={() => setDeleteMessageId(null)}
                    onConfirm={() => {
                        onDeleteMessage(deleteMessageId);
                        setDeleteMessageId(null);
                    }}
                />
            )}
        </div>
    )
}

export default MessagesList;