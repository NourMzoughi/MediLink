import { useEffect, useState } from "react";

const API = "http://localhost:8081";

export default function RiskPage() {
    const [risks, setRisks] = useState([]);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState("");

    async function load() {
        try {
            setLoading(true);
            setError("");
            const response = await fetch(`${API}/api/risk/at-risk`);
            if (!response.ok) throw new Error(`HTTP ${response.status}`);
            const data = await response.json();
            setRisks(data);
        } catch (err) {
            setError(err.message);
        } finally {
            setLoading(false);
        }
    }

    useEffect(() => {
        load();
    }, []);

    const high = risks.filter(r => r.level === "HIGH").length;
    const medium = risks.filter(r => r.level === "MEDIUM").length;
    const low = risks.filter(r => r.level === "LOW").length;

    return (
        <section className="content">
            <h1>Analyse des risques</h1>
            <p className="subtitle">
                Score de risque de non-paiement calculé automatiquement pour chaque facture.
            </p>

            <div className="stats">
                <div className="stat">
                    <span>🔴 Risque élevé</span>
                    <strong>{high}</strong>
                </div>
                <div className="stat">
                    <span>🟡 Risque moyen</span>
                    <strong>{medium}</strong>
                </div>
                <div className="stat">
                    <span>🟢 Risque faible</span>
                    <strong>{low}</strong>
                </div>
            </div>

            {error && <div className="error">Erreur : {error}</div>}

            <div className="table-card">
                <div className="table-heading">
                    <h2>Factures à risque</h2>
                    <button className="primary" onClick={load}>↻ Actualiser</button>
                </div>

                {loading ? (
                    <p>Chargement...</p>
                ) : (
                    <div className="table-wrap">
                        <table>
                            <thead>
                            <tr>
                                <th>Facture</th>
                                <th>Score</th>
                                <th>Niveau</th>
                                <th>Raisons</th>
                            </tr>
                            </thead>
                            <tbody>
                            {risks.map(r => (
                                <tr key={r.invoiceId}>
                                    <td><strong>{r.invoiceNumber}</strong></td>
                                    <td>{r.score} / 100</td>
                                    <td>
                      <span className={`risk risk-${r.level.toLowerCase()}`}>
                        {r.level}
                      </span>
                                    </td>
                                    <td>
                                        <ul className="reasons">
                                            {r.reasons.map((reason, i) => (
                                                <li key={i}>{reason}</li>
                                            ))}
                                        </ul>
                                    </td>
                                </tr>
                            ))}
                            {risks.length === 0 && (
                                <tr><td colSpan="4" className="empty">Aucune facture à risque 🎉</td></tr>
                            )}
                            </tbody>
                        </table>
                    </div>
                )}
            </div>
        </section>
    );
}