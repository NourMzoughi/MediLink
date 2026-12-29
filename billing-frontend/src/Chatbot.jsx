import { useState } from "react";
import "./Chatbot.css";
import { api } from "./api";

export default function Chatbot() {
    const [open, setOpen] = useState(false);
    const [message, setMessage] = useState("");
    const [messages, setMessages] = useState([
        {
            role: "assistant",
            text: "Bonjour ! Je suis votre assistant HealthCare. Comment puis-je vous aider ?"
        }
    ]);

    async function sendMessage(event) {
        event.preventDefault();

        const text = message.trim();
        if (!text) return;

        setMessage("");

        setMessages(previous => [
            ...previous,
            { role: "user", text }
        ]);

        try {
            const response = await api("/api/chat", {
                method: "POST",
                headers: {
                    "Content-Type": "application/json"
                },
                body: JSON.stringify({ message: text })
            });

            if (!response.ok) {
                throw new Error(`Erreur HTTP ${response.status}`);
            }

            const data = await response.json();

            setMessages(previous => [
                ...previous,
                { role: "assistant", text: data.reply }
            ]);

        } catch (error) {
            setMessages(previous => [
                ...previous,
                {
                    role: "assistant",
                    text: "Impossible de contacter le serveur. Vérifiez que Spring Boot fonctionne."
                }
            ]);
        }
    }

    return (
        <div className="chatbot-container">
            {open && (
                <section className="chatbot-window">
                    <div className="chatbot-header">
                        <strong>🤖 HealthCare AI Assistant</strong>
                        <button type="button" onClick={() => setOpen(false)}>
                            ✕
                        </button>
                    </div>

                    <div className="chatbot-messages">
                        {messages.map((item, index) => (
                            <div
                                key={index}
                                className={`chatbot-message ${item.role}`}
                            >
                                {item.text}
                            </div>
                        ))}
                    </div>

                    <form className="chatbot-form" onSubmit={sendMessage}>
                        <input
                            value={message}
                            onChange={event => setMessage(event.target.value)}
                            placeholder="Posez votre question..."
                        />
                        <button type="submit">Envoyer</button>
                    </form>
                </section>
            )}

            <button
                type="button"
                className="chatbot-toggle"
                onClick={() => setOpen(!open)}
            >
                {open ? "✕" : "💬"}
            </button>
        </div>
    );
}