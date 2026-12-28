import { useEffect, useState } from "react";
import "./App.css";
import Chatbot from "./Chatbot";
import RiskPage from "./RiskPage";

import { api, downloadInvoice } from "./api";

function App() {
  const [page, setPage] = useState("invoices");
  const [invoices, setInvoices] = useState([]);
  const [payments, setPayments] = useState([]);
  const [editing, setEditing] = useState(null);
  const [error, setError] = useState("");
  const [form, setForm] = useState({});

  async function request(url, options = {}) {
    const response = await api(url, {
      ...options,
      headers: {
        "Content-Type": "application/json",
        ...options.headers,
      },
    });

    if (!response.ok) {
      const message = await response.text();
      throw new Error(message || `Erreur HTTP ${response.status}`);
    }

    if (response.status === 204) return null;
    const text = await response.text();
    return text ? JSON.parse(text) : null;
  }

  async function loadData() {
    try {
      setError("");
      const [invoiceData, paymentData] = await Promise.all([
        request("/api/invoices"),
        request("/api/payments"),
      ]);
      setInvoices(invoiceData);
      setPayments(paymentData);
    } catch (err) {
      setError(err.message);
    }
  }

  useEffect(() => {
    loadData();
  }, []);

  function startNew() {
    setEditing("new");
    setForm(
        page === "invoices"
            ? {
              invoiceNumber: "",
              patientId: "",
              consultationId: "",
              totalAmount: "",
              status: "PENDING",
              issueDate: new Date().toISOString().slice(0, 10),
              dueDate: "",
            }
            : {
              invoiceId: invoices[0]?.id || "",
              amount: "",
              method: "CARD",
              status: "PENDING",
              paymentDate: new Date().toISOString().slice(0, 10),
              transactionReference: "",
            }
    );
  }

  function startEdit(item) {
    setEditing(item.id);
    setForm(
        page === "invoices"
            ? { ...item }
            : {
              invoiceId: item.invoice?.id || "",
              amount: item.amount,
              method: item.method,
              status: item.status,
              paymentDate: item.paymentDate || "",
              transactionReference: item.transactionReference || "",
            }
    );
  }

  async function saveItem(event) {
    event.preventDefault();

    try {
      setError("");
      let url;
      let body;

      if (page === "invoices") {
        url = "/api/invoices";
        body = {
          ...form,
          patientId: Number(form.patientId),
          consultationId: form.consultationId
              ? Number(form.consultationId)
              : null,
          totalAmount: Number(form.totalAmount),
        };
      } else {
        url = "/api/payments";
        body = {
          amount: Number(form.amount),
          invoice: { id: Number(form.invoiceId) },
          method: form.method,
          status: form.status,
          paymentDate: form.paymentDate || null,
          transactionReference: form.transactionReference,
        };
      }

      if (editing !== "new") {
        url += `/${editing}`;
        await request(url, {
          method: "PUT",
          body: JSON.stringify(body),
        });
      } else {
        await request(url, {
          method: "POST",
          body: JSON.stringify(body),
        });
      }

      setEditing(null);
      await loadData();
    } catch (err) {
      setError(err.message);
    }
  }

  async function deleteItem(id) {
    if (!window.confirm("Confirmer la suppression ?")) return;

    try {
      setError("");
      await request(
          `/api/${page}/${id}`,
          { method: "DELETE" }
      );
      await loadData();
    } catch (err) {
      setError(err.message);
    }
  }

  const isInvoice = page === "invoices";
  const isPayment = page === "payments";
  const isRisk = page === "risk";
  const items = isInvoice ? invoices : payments;

  return (
      <div className="app">
        <aside className="sidebar">
          <h2>HealthCare</h2>
          <p className="side-label">GESTION FINANCIÈRE</p>
          <button
              className={isInvoice ? "nav active" : "nav"}
              onClick={() => { setPage("invoices"); setEditing(null); }}
          >
            📄 Factures
          </button>
          <button
              className={isPayment ? "nav active" : "nav"}
              onClick={() => { setPage("payments"); setEditing(null); }}
          >
            💳 Paiements
          </button>
          <button
              className={isRisk ? "nav active" : "nav"}
              onClick={() => { setPage("risk"); setEditing(null); }}
          >
            ⚠️ Risques
          </button>
          <div className="side-footer">Billing Service</div>
        </aside>

        <main className="main">
          <header className="topbar">
            <span>
              Gestion médicale /{" "}
              {isRisk ? "Risques" : isInvoice ? "Factures" : "Paiements"}
            </span>
            <span>Administrateur</span>
          </header>

          {isRisk ? (
              <RiskPage />
          ) : (
              <section className="content">
                <h1>{isInvoice ? "Gestion des factures" : "Gestion des paiements"}</h1>
                <p className="subtitle">
                  Gérez les {isInvoice ? "factures des patients" : "transactions"} de votre plateforme.
                </p>

                <div className="stats">
                  <div className="stat">
                    <span>Total factures</span>
                    <strong>{invoices.length}</strong>
                  </div>
                  <div className="stat">
                    <span>Total paiements</span>
                    <strong>{payments.length}</strong>
                  </div>
                  <div className="stat">
                    <span>Montant facturé</span>
                    <strong>
                      {invoices.reduce((sum, i) => sum + Number(i.totalAmount || 0), 0).toFixed(2)} TND
                    </strong>
                  </div>
                </div>

                {error && <div className="error">Erreur : {error}</div>}

                <div className="table-card">
                  <div className="table-heading">
                    <h2>{isInvoice ? "Liste des factures" : "Liste des paiements"}</h2>
                    <button className="primary" onClick={startNew}>
                      + Ajouter
                    </button>
                  </div>

                  {editing !== null && (
                      <form className="form" onSubmit={saveItem}>
                        <h3>{editing === "new" ? "Nouvel enregistrement" : "Modifier"}</h3>

                        {isInvoice ? (
                            <>
                              <label>Numéro de facture</label>
                              <input required value={form.invoiceNumber || ""} onChange={e => setForm({...form, invoiceNumber:e.target.value})}/>
                              <label>ID Patient</label>
                              <input required type="number" value={form.patientId ?? ""} onChange={e => setForm({...form, patientId:e.target.value})}/>
                              <label>ID Consultation</label>
                              <input type="number" value={form.consultationId ?? ""} onChange={e => setForm({...form, consultationId:e.target.value})}/>
                              <label>Montant (TND)</label>
                              <input required type="number" step="0.01" min="0" value={form.totalAmount ?? ""} onChange={e => setForm({...form, totalAmount:e.target.value})}/>
                              <label>Statut</label>
                              <select value={form.status} onChange={e => setForm({...form, status:e.target.value})}>
                                {["DRAFT","PENDING","PAID","OVERDUE","CANCELLED"].map(x => <option key={x}>{x}</option>)}
                              </select>
                              <label>Date d'émission</label>
                              <input type="date" value={form.issueDate || ""} onChange={e => setForm({...form, issueDate:e.target.value})}/>
                              <label>Date d'échéance</label>
                              <input type="date" value={form.dueDate || ""} onChange={e => setForm({...form, dueDate:e.target.value})}/>
                            </>
                        ) : (
                            <>
                              <label>Facture associée</label>
                              <select required value={form.invoiceId} onChange={e => setForm({...form, invoiceId:e.target.value})}>
                                <option value="">Choisir une facture</option>
                                {invoices.map(i => <option key={i.id} value={i.id}>{i.invoiceNumber} — {i.totalAmount} TND</option>)}
                              </select>
                              <label>Montant (TND)</label>
                              <input required type="number" step="0.01" min="0" value={form.amount ?? ""} onChange={e => setForm({...form, amount:e.target.value})}/>
                              <label>Méthode</label>
                              <select value={form.method} onChange={e => setForm({...form, method:e.target.value})}>
                                {["CASH","BANK_TRANSFER","CARD"].map(x => <option key={x}>{x}</option>)}
                              </select>
                              <label>Statut</label>
                              <select value={form.status} onChange={e => setForm({...form, status:e.target.value})}>
                                {["PENDING","COMPLETED","FAILED","REFUNDED"].map(x => <option key={x}>{x}</option>)}
                              </select>
                              <label>Date de paiement</label>
                              <input type="date" value={form.paymentDate || ""} onChange={e => setForm({...form, paymentDate:e.target.value})}/>
                              <label>Référence transaction</label>
                              <input value={form.transactionReference || ""} onChange={e => setForm({...form, transactionReference:e.target.value})}/>
                            </>
                        )}

                        <div className="form-actions">
                          <button className="primary" type="submit">Enregistrer</button>
                          <button type="button" onClick={() => setEditing(null)}>Annuler</button>
                        </div>
                      </form>
                  )}

                  <div className="table-wrap">
                    <table>
                      <thead>
                      {isInvoice ? (
                          <tr><th>ID</th><th>Facture</th><th>Patient</th><th>Montant</th><th>Statut</th><th>Actions</th></tr>
                      ) : (
                          <tr><th>ID</th><th>Facture</th><th>Montant</th><th>Méthode</th><th>Statut</th><th>Actions</th></tr>
                      )}
                      </thead>
                      <tbody>
                      {items.map(item => (
                          <tr key={item.id}>
                            <td>{item.id}</td>
                            {isInvoice ? (
                                <>
                                  <td>{item.invoiceNumber}</td>
                                  <td>{item.patientId}</td>
                                  <td>{item.totalAmount} TND</td>
                                  <td><span className="status">{item.status}</span></td>
                                </>
                            ) : (
                                <>
                                  <td>{item.invoice?.invoiceNumber || `#${item.invoice?.id || ""}`}</td>
                                  <td>{item.amount} TND</td>
                                  <td>{item.method}</td>
                                  <td><span className="status">{item.status}</span></td>
                                </>
                            )}
                            <td>
                              <button className="edit" onClick={() => startEdit(item)}>Modifier</button>
                              <button className="delete" onClick={() => deleteItem(item.id)}>Supprimer</button>
                              {isInvoice && (
                                  <button
                                      className="pdf"
                                      onClick={() => downloadInvoice(item.id).catch(err => setError(err.message))}
                                  >
                                    📄 PDF
                                  </button>
                              )}
                            </td>
                          </tr>
                      ))}
                      {items.length === 0 && (
                          <tr><td colSpan="6" className="empty">Aucun enregistrement pour le moment.</td></tr>
                      )}
                      </tbody>
                    </table>
                  </div>
                  <button className="refresh" onClick={loadData}>↻ Actualiser</button>
                </div>
              </section>
          )}
        </main>

        <Chatbot />
      </div>
  );
}

export default App;