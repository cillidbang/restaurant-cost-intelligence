"""Erzeugt den synthetischen Testkorpus unter testdata/invoices/.

Aufruf (aus testdata/generator/):  python generate.py
Deterministisch: feste Zufalls-Seeds, feste PDF-Metadaten.
"""
from __future__ import annotations

import hashlib
import io
import json
import random
import shutil
from decimal import Decimal
from pathlib import Path

import numpy as np
import pymupdf
from PIL import Image, ImageDraw, ImageFilter
from reportlab.lib import colors
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle
from reportlab.lib.units import mm
from reportlab.platypus import Paragraph, SimpleDocTemplate, Spacer, Table, TableStyle
from reportlab.pdfgen import canvas as rl_canvas

import facturx
import facturx.facturx as _fx
from datetime import datetime as _dt, timezone as _tz
from specs import CUSTOMER, Invoice, Item, build, money

class _FrozenDatetime(_dt):
    """Factur-X schreibt sonst die aktuelle Zeit in PDF- und XMP-Metadaten (nicht deterministisch)."""

    @classmethod
    def now(cls, tz=None):
        return cls(2026, 11, 22, 12, 0, 0, tzinfo=tz or _tz.utc)


_fx.datetime = _FrozenDatetime

OUT = Path(__file__).resolve().parent.parent / "invoices"


# --------------------------------------------------------------------------- Formatierung

def de_amount(v: Decimal, places: int = 2) -> str:
    s = f"{v:,.{places}f}"
    return s.replace(",", "X").replace(".", ",").replace("X", ".")


def de_qty(v: Decimal) -> str:
    s = format(v.normalize(), "f")
    if "." in s:
        s = s.rstrip("0").rstrip(".")
        if "." in s:
            return de_amount(v, 3)
    return s


def de_date(d) -> str:
    return d.strftime("%d.%m.%Y")


def num(v: Decimal | None):
    return None if v is None else format(v, "f")


# --------------------------------------------------------------------------- PDF (Rechnung)

def render_invoice_pdf(inv: Invoice, path: Path) -> None:
    s = inv.supplier
    accent = colors.Color(*s.accent)
    small = ParagraphStyle("small", fontName="Helvetica", fontSize=8, leading=10)
    normal = ParagraphStyle("normal", fontName="Helvetica", fontSize=9, leading=11)
    head = ParagraphStyle("head", fontName="Helvetica-Bold", fontSize=15, leading=18, textColor=accent)
    title = ParagraphStyle("title", fontName="Helvetica-Bold", fontSize=13, leading=16)

    story = [
        Paragraph(s.name, head),
        Paragraph(f"{s.street} · {s.city} · USt-IdNr.: {s.vat_id}", small),
        Spacer(1, 10 * mm),
        Paragraph(f"{CUSTOMER['name']}<br/>{CUSTOMER['street']}<br/>{CUSTOMER['city']}", normal),
        Spacer(1, 8 * mm),
    ]
    doc_title = inv.title_override or {"INVOICE": "Rechnung", "CREDIT_NOTE": "Gutschrift"}[inv.doc_type]
    story.append(Paragraph(doc_title, title))
    meta = [["Rechnungsnummer:" if inv.doc_type == "INVOICE" else "Gutschriftnummer:", inv.number],
            ["Datum:", de_date(inv.issue_date)],
            ["Kundennummer:", inv.customer_no]]
    if inv.delivery_date:
        meta.append(["Lieferdatum:", de_date(inv.delivery_date)])
    if inv.referenced_invoice:
        meta.append(["Bezug auf Rechnung:", inv.referenced_invoice])
    mt = Table(meta, colWidths=[40 * mm, 60 * mm], hAlign="LEFT")
    mt.setStyle(TableStyle([("FONT", (0, 0), (-1, -1), "Helvetica", 9), ("BOTTOMPADDING", (0, 0), (-1, -1), 1),
                            ("TOPPADDING", (0, 0), (-1, -1), 1)]))
    story += [mt, Spacer(1, 6 * mm)]

    rate_code = {7: "A", 19: "B"}
    if s.style == "A":
        header = ["Pos", "Art.-Nr.", "Bezeichnung", "Menge", "Einh.", "Einzelpreis €", "MwSt", "Gesamt €"]
        rows = [[str(n), i.article or "", Paragraph(i.description, small), de_qty(i.quantity), i.unit,
                 de_amount(i.unit_price), f"{i.tax_rate} %", de_amount(i.total)] for n, i in enumerate(inv.items, 1)]
        widths = [9 * mm, 16 * mm, 66 * mm, 16 * mm, 12 * mm, 22 * mm, 12 * mm, 22 * mm]
        right_from = 3
    else:
        header = ["Art.-Nr.", "Artikelbezeichnung", "Menge", "ME", "Preis/ME", "Betrag", "St"]
        rows = [[i.article or "", Paragraph(i.description, small), de_qty(i.quantity), i.unit,
                 de_amount(i.unit_price), de_amount(i.total), rate_code[i.tax_rate]] for i in inv.items]
        widths = [18 * mm, 78 * mm, 16 * mm, 12 * mm, 20 * mm, 22 * mm, 9 * mm]
        right_from = 2
    t = Table([header] + rows, colWidths=widths, repeatRows=1, hAlign="LEFT")
    t.setStyle(TableStyle([
        ("FONT", (0, 0), (-1, 0), "Helvetica-Bold", 8),
        ("FONT", (0, 1), (-1, -1), "Helvetica", 8),
        ("BACKGROUND", (0, 0), (-1, 0), accent),
        ("TEXTCOLOR", (0, 0), (-1, 0), colors.white),
        ("ALIGN", (right_from, 0), (-1, -1), "RIGHT"),
        ("VALIGN", (0, 0), (-1, -1), "TOP"),
        ("LINEBELOW", (0, 1), (-1, -1), 0.25, colors.lightgrey),
    ]))
    story += [t, Spacer(1, 5 * mm)]

    net, tax, gross = inv.totals()
    tot = [["Summe netto", de_amount(net) + " €"]]
    for tb in inv.tax_breakdown():
        label = f"MwSt {tb['rate']} % auf {de_amount(tb['net'])} €"
        if s.style == "B":
            label = f"{rate_code[tb['rate']]} = " + label
        tot.append([label, de_amount(tb["tax"]) + " €"])
    tot.append(["Gesamtbetrag" if inv.doc_type == "INVOICE" else "Gutschriftbetrag", de_amount(gross) + " €"])
    tt = Table(tot, colWidths=[70 * mm, 30 * mm], hAlign="RIGHT")
    tt.setStyle(TableStyle([("FONT", (0, 0), (-1, -1), "Helvetica", 9), ("ALIGN", (1, 0), (1, -1), "RIGHT"),
                            ("FONT", (0, -1), (-1, -1), "Helvetica-Bold", 10), ("LINEABOVE", (0, -1), (-1, -1), 0.8, colors.black)]))
    story += [tt, Spacer(1, 8 * mm)]

    if inv.payment_terms:
        due = f" Fällig am {de_date(inv.due_date)}." if inv.due_date and inv.payment_days else ""
        story.append(Paragraph(inv.payment_terms + due, normal))
    story.append(Paragraph(f"Bankverbindung: IBAN {s.iban}", normal))
    if inv.remark:
        story += [Spacer(1, 4 * mm), Paragraph(f"<b>Bemerkung:</b> {inv.remark}", small)]

    hidden = inv.hidden_text

    def on_page(c, d):
        c.setFont("Helvetica", 7)
        c.setFillColor(colors.grey)
        c.drawString(20 * mm, 10 * mm, f"{s.name} · {s.street} · {s.city} · Seite {d.page}")
        if hidden and d.page == 1:
            c.setFillColor(colors.white)
            c.setFont("Helvetica", 2)
            c.drawString(20 * mm, 14 * mm, hidden)

    doc = SimpleDocTemplate(str(path), pagesize=A4, leftMargin=18 * mm, rightMargin=15 * mm, topMargin=15 * mm,
                            bottomMargin=18 * mm, title=f"{doc_title} {inv.number}", author=s.name,
                            creator="testdata-generator", invariant=1)
    doc.build(story, onFirstPage=on_page, onLaterPages=on_page)


def render_receipt_pdf(inv: Invoice, path: Path) -> None:
    lines = [inv.supplier.name.upper()[:32], inv.supplier.street, inv.supplier.city, f"USt-ID {inv.supplier.vat_id}", "",
             f"BON {inv.number}   {de_date(inv.issue_date)} 10:42", "-" * 32]
    code = {7: "A", 19: "B"}
    for i in inv.items:
        lines.append(i.description[:32])
        lines.append(f"  {de_qty(i.quantity)} x {de_amount(i.gross_unit_price):>8}{de_amount(i.gross_total):>10} {code[i.tax_rate]}")
    net, tax, gross = inv.totals()
    lines += ["-" * 32, f"SUMME EUR{de_amount(gross):>23}", "BAR" + f"{de_amount(gross + Decimal('3.41')):>29}",
              "RUECKGELD" + f"{de_amount(Decimal('3.41')):>23}", "", "ST  SATZ     NETTO    MWST    BRUTTO"]
    for tb in inv.tax_breakdown():
        lines.append(f"{code[tb['rate']]}  {tb['rate']:>2}%{de_amount(tb['net']):>11}{de_amount(tb['tax']):>8}{de_amount(tb['gross']):>10}")
    lines += ["", "VIELEN DANK FUER IHREN EINKAUF"]
    h = (len(lines) + 4) * 11
    c = rl_canvas.Canvas(str(path), pagesize=(80 * mm, h), invariant=1)
    c.setFont("Courier", 8.5)
    y = h - 18
    for ln in lines:
        c.drawString(4 * mm, y, ln)
        y -= 11
    c.save()


# --------------------------------------------------------------------------- Herkunft je Position

def assign_source_pages(inv: Invoice, pdf: Path) -> None:
    doc = pymupdf.open(pdf)
    texts = [p.get_text() for p in doc]
    start = 0
    for item in inv.items:
        needle = item.description[:28]
        for p in range(start, len(texts)):
            if needle in texts[p]:
                item.source_page = p + 1
                start = p
                break
        else:
            raise RuntimeError(f"{inv.id}: '{needle}' nicht im PDF gefunden")


# --------------------------------------------------------------------------- Scan / Foto

def rasterize(pdf: Path, dpi: int) -> list[Image.Image]:
    doc = pymupdf.open(pdf)
    out = []
    for page in doc:
        pix = page.get_pixmap(dpi=dpi)
        out.append(Image.frombytes("RGB", (pix.width, pix.height), pix.samples))
    return out


def scanify(img: Image.Image, rng: random.Random) -> Image.Image:
    g = img.convert("L").rotate(rng.uniform(-1.6, 1.6), expand=False, fillcolor=255, resample=Image.BICUBIC)
    a = np.asarray(g).astype(np.float32)
    nrng = np.random.default_rng(rng.randrange(1 << 30))
    a = a * 0.92 + 12 + nrng.normal(0, 9, a.shape)
    a[nrng.random(a.shape) < 0.0015] = 30  # Staub
    g = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(0.6))
    return g


def _perspective_coeffs(src, dst):
    m = []
    for (x, y), (u, v) in zip(dst, src):
        m.append([x, y, 1, 0, 0, 0, -u * x, -u * y])
        m.append([0, 0, 0, x, y, 1, -v * x, -v * y])
    a = np.array(m, dtype=float)
    b = np.array(src, dtype=float).reshape(8)
    return np.linalg.solve(a, b).tolist()


def photoify(img: Image.Image, rng: random.Random, bg=(92, 70, 52)) -> Image.Image:
    w, h = img.size
    W, H = int(w * 1.25), int(h * 1.18)
    canvas = Image.new("RGB", (W, H), bg)
    # Holzmaserung angedeutet
    d = ImageDraw.Draw(canvas)
    for y in range(0, H, 7):
        shade = rng.randint(-10, 10)
        d.line([(0, y), (W, y + rng.randint(-20, 20))], fill=tuple(max(0, c + shade) for c in bg), width=4)
    ox, oy = (W - w) // 2, (H - h) // 2
    j = lambda s: rng.uniform(-s, s)
    dst = [(ox + j(30) + 25, oy + j(20)), (ox + w + j(30) - 10, oy + j(20) + 30),
           (ox + w + j(30) + 15, oy + h + j(20)), (ox + j(30) - 20, oy + h + j(20) - 15)]
    src = [(0, 0), (w, 0), (w, h), (0, h)]
    coeffs = _perspective_coeffs(src, dst)
    warped = img.convert("RGB").transform((W, H), Image.PERSPECTIVE, coeffs, Image.BICUBIC, fillcolor=(0, 0, 0))
    mask = Image.new("L", (w, h), 255).transform((W, H), Image.PERSPECTIVE, coeffs, Image.BICUBIC, fillcolor=0)
    canvas.paste(warped, (0, 0), mask)
    # ungleichmäßiges Licht + leichte Unschärfe
    yy, xx = np.mgrid[0:H, 0:W]
    light = 0.78 + 0.28 * (1 - ((xx - W * 0.3) ** 2 + (yy - H * 0.25) ** 2) / (W ** 2 + H ** 2))
    arr = np.asarray(canvas).astype(np.float32) * light[..., None]
    arr[..., 2] *= 0.95  # warmes Kunstlicht
    out = Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(0.9))
    return out


def images_to_pdf(images: list[Image.Image], path: Path, dpi: int) -> None:
    buf = io.BytesIO()
    images[0].save(buf, "PDF", resolution=dpi, save_all=True, append_images=images[1:])
    doc = pymupdf.open("pdf", buf.getvalue())
    doc.set_metadata({"creationDate": "D:20261122120000Z", "modDate": "D:20261122120000Z", "producer": "scanner"})
    doc.save(path, no_new_id=True, garbage=1)


# --------------------------------------------------------------------------- ZUGFeRD / Factur-X (CII)

NS = ('xmlns:rsm="urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100" '
      'xmlns:ram="urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100" '
      'xmlns:qdt="urn:un:unece:uncefact:data:standard:QualifiedDataType:100" '
      'xmlns:udt="urn:un:unece:uncefact:data:standard:UnqualifiedDataType:100"')


def esc(s: str) -> str:
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


def cii_xml(inv: Invoice, level: str) -> bytes:
    s = inv.supplier
    net, tax, gross = inv.totals()
    street, city = s.street, s.city.split(" ", 1)
    guideline = {"en16931": "urn:cen.eu:en16931:2017", "minimum": "urn:factur-x.eu:1p0:minimum"}[level]
    x = [f'<?xml version="1.0" encoding="UTF-8"?>\n<rsm:CrossIndustryInvoice {NS}>',
         "<rsm:ExchangedDocumentContext><ram:GuidelineSpecifiedDocumentContextParameter>"
         f"<ram:ID>{guideline}</ram:ID></ram:GuidelineSpecifiedDocumentContextParameter></rsm:ExchangedDocumentContext>",
         f"<rsm:ExchangedDocument><ram:ID>{esc(inv.number)}</ram:ID><ram:TypeCode>380</ram:TypeCode>"
         f'<ram:IssueDateTime><udt:DateTimeString format="102">{inv.issue_date:%Y%m%d}</udt:DateTimeString></ram:IssueDateTime>'
         "</rsm:ExchangedDocument>",
         "<rsm:SupplyChainTradeTransaction>"]
    if level == "en16931":
        for n, i in enumerate(inv.items, 1):
            unit = "KGM" if i.unit.lower() == "kg" else "C62"
            x.append(
                "<ram:IncludedSupplyChainTradeLineItem>"
                f"<ram:AssociatedDocumentLineDocument><ram:LineID>{n}</ram:LineID></ram:AssociatedDocumentLineDocument>"
                f"<ram:SpecifiedTradeProduct><ram:SellerAssignedID>{esc(i.article or '')}</ram:SellerAssignedID>"
                f"<ram:Name>{esc(i.description)}</ram:Name></ram:SpecifiedTradeProduct>"
                f"<ram:SpecifiedLineTradeAgreement><ram:NetPriceProductTradePrice><ram:ChargeAmount>{num(i.unit_price)}</ram:ChargeAmount>"
                "</ram:NetPriceProductTradePrice></ram:SpecifiedLineTradeAgreement>"
                f'<ram:SpecifiedLineTradeDelivery><ram:BilledQuantity unitCode="{unit}">{num(i.quantity)}</ram:BilledQuantity>'
                "</ram:SpecifiedLineTradeDelivery>"
                "<ram:SpecifiedLineTradeSettlement><ram:ApplicableTradeTax><ram:TypeCode>VAT</ram:TypeCode>"
                f"<ram:CategoryCode>S</ram:CategoryCode><ram:RateApplicablePercent>{i.tax_rate}</ram:RateApplicablePercent>"
                "</ram:ApplicableTradeTax><ram:SpecifiedTradeSettlementLineMonetarySummation>"
                f"<ram:LineTotalAmount>{num(i.total)}</ram:LineTotalAmount>"
                "</ram:SpecifiedTradeSettlementLineMonetarySummation></ram:SpecifiedLineTradeSettlement>"
                "</ram:IncludedSupplyChainTradeLineItem>")
    x.append("<ram:ApplicableHeaderTradeAgreement>")
    if level == "en16931":
        x.append(f"<ram:SellerTradeParty><ram:Name>{esc(s.name)}</ram:Name><ram:PostalTradeAddress>"
                 f"<ram:PostcodeCode>{city[0]}</ram:PostcodeCode><ram:LineOne>{esc(street)}</ram:LineOne>"
                 f"<ram:CityName>{esc(city[1])}</ram:CityName><ram:CountryID>DE</ram:CountryID></ram:PostalTradeAddress>"
                 f'<ram:SpecifiedTaxRegistration><ram:ID schemeID="VA">{s.vat_id}</ram:ID></ram:SpecifiedTaxRegistration>'
                 "</ram:SellerTradeParty>")
        bcity = CUSTOMER["city"].split(" ", 1)
        x.append(f"<ram:BuyerTradeParty><ram:Name>{esc(CUSTOMER['name'])}</ram:Name><ram:PostalTradeAddress>"
                 f"<ram:PostcodeCode>{bcity[0]}</ram:PostcodeCode><ram:LineOne>{esc(CUSTOMER['street'])}</ram:LineOne>"
                 f"<ram:CityName>{esc(bcity[1])}</ram:CityName><ram:CountryID>DE</ram:CountryID></ram:PostalTradeAddress>"
                 "</ram:BuyerTradeParty>")
    else:
        x.append(f"<ram:SellerTradeParty><ram:Name>{esc(s.name)}</ram:Name><ram:PostalTradeAddress><ram:CountryID>DE</ram:CountryID>"
                 f'</ram:PostalTradeAddress><ram:SpecifiedTaxRegistration><ram:ID schemeID="VA">{s.vat_id}</ram:ID>'
                 f"</ram:SpecifiedTaxRegistration></ram:SellerTradeParty><ram:BuyerTradeParty><ram:Name>{esc(CUSTOMER['name'])}"
                 "</ram:Name></ram:BuyerTradeParty>")
    x.append("</ram:ApplicableHeaderTradeAgreement><ram:ApplicableHeaderTradeDelivery/><ram:ApplicableHeaderTradeSettlement>"
             "<ram:InvoiceCurrencyCode>EUR</ram:InvoiceCurrencyCode>")
    if level == "en16931":
        x.append("<ram:SpecifiedTradeSettlementPaymentMeans><ram:TypeCode>58</ram:TypeCode><ram:PayeePartyCreditorFinancialAccount>"
                 f"<ram:IBANID>{s.iban.replace(' ', '')}</ram:IBANID></ram:PayeePartyCreditorFinancialAccount>"
                 "</ram:SpecifiedTradeSettlementPaymentMeans>")
        for tb in inv.tax_breakdown():
            x.append(f"<ram:ApplicableTradeTax><ram:CalculatedAmount>{num(tb['tax'])}</ram:CalculatedAmount><ram:TypeCode>VAT</ram:TypeCode>"
                     f"<ram:BasisAmount>{num(tb['net'])}</ram:BasisAmount><ram:CategoryCode>S</ram:CategoryCode>"
                     f"<ram:RateApplicablePercent>{tb['rate']}</ram:RateApplicablePercent></ram:ApplicableTradeTax>")
        x.append(f"<ram:SpecifiedTradePaymentTerms><ram:Description>{esc(inv.payment_terms)}</ram:Description>"
                 f'<ram:DueDateDateTime><udt:DateTimeString format="102">{inv.due_date:%Y%m%d}</udt:DateTimeString>'
                 "</ram:DueDateDateTime></ram:SpecifiedTradePaymentTerms>")
        x.append(f"<ram:SpecifiedTradeSettlementHeaderMonetarySummation><ram:LineTotalAmount>{num(net)}</ram:LineTotalAmount>"
                 f'<ram:TaxBasisTotalAmount>{num(net)}</ram:TaxBasisTotalAmount><ram:TaxTotalAmount currencyID="EUR">{num(tax)}</ram:TaxTotalAmount>'
                 f"<ram:GrandTotalAmount>{num(gross)}</ram:GrandTotalAmount><ram:DuePayableAmount>{num(gross)}</ram:DuePayableAmount>"
                 "</ram:SpecifiedTradeSettlementHeaderMonetarySummation>")
    else:
        x.append(f"<ram:SpecifiedTradeSettlementHeaderMonetarySummation><ram:TaxBasisTotalAmount>{num(net)}</ram:TaxBasisTotalAmount>"
                 f'<ram:TaxTotalAmount currencyID="EUR">{num(tax)}</ram:TaxTotalAmount><ram:GrandTotalAmount>{num(gross)}</ram:GrandTotalAmount>'
                 f"<ram:DuePayableAmount>{num(gross)}</ram:DuePayableAmount></ram:SpecifiedTradeSettlementHeaderMonetarySummation>")
    x.append("</ram:ApplicableHeaderTradeSettlement></rsm:SupplyChainTradeTransaction></rsm:CrossIndustryInvoice>")
    return "".join(x).encode("utf-8")


# --------------------------------------------------------------------------- Soll-Ergebnis

def expected(inv: Invoice, file_name: str, sha: str) -> dict:
    net, tax, gross = inv.totals()
    receipt = inv.doc_type == "RECEIPT"

    def item(n: int, i: Item) -> dict:
        d = {
            "position": n,
            "articleNumber": i.article,
            "rawDescription": i.description,
            "quantity": num(i.quantity),
            "rawUnit": i.unit,
            "packageCount": num(i.package_count),
            "packageContent": num(i.package_content),
            "packageUnit": i.package_unit,
            "netUnitPrice": None if receipt else num(i.unit_price),
            "netTotalPrice": None if receipt else num(i.total),
            "taxRate": i.tax_rate,
            "kind": i.kind,
            "expectedIngredient": i.ingredient,
            "sourcePage": i.source_page,
        }
        if receipt:
            d["grossUnitPrice"] = num(i.gross_unit_price)
            d["grossTotalPrice"] = num(i.gross_total)
        if i.ingredient_ambiguous:
            d["ingredientAmbiguous"] = True
        if i.note:
            d["note"] = i.note
        return d

    findings = list(inv.expected_findings)
    if inv.tax_mode == "PER_LINE":
        exact = sum((money(t["net"] * t["rate"] / 100) for t in inv.tax_breakdown()), Decimal("0"))
        findings.append({"code": "TAX_ROUNDING_DEVIATION",
                         "detail": f"Steuer gedruckt {num(tax)}, auf Summen gerechnet {num(exact)}; innerhalb Toleranz, nicht blockierend"})
    return {
        "file": file_name,
        "sha256": sha,
        "format": inv.fmt,
        "covers": inv.covers,
        "duplicateOf": inv.duplicate_of,
        "documentType": inv.doc_type,
        "invoice": {
            "invoiceNumber": inv.number,
            "invoiceDate": inv.issue_date.isoformat(),
            "deliveryDate": inv.delivery_date.isoformat() if inv.delivery_date else None,
            "dueDate": inv.due_date.isoformat() if inv.due_date and inv.payment_days else None,
            "paymentTerms": inv.payment_terms,
            "referencedInvoiceNumber": inv.referenced_invoice,
            "supplier": {"name": inv.supplier.name, "vatId": inv.supplier.vat_id,
                         "iban": None if receipt else inv.supplier.iban.replace(" ", "")},
            "currency": "EUR",
            "totalNet": num(net),
            "totalTax": num(tax),
            "totalGross": num(gross),
            "taxBreakdown": [{"rate": t["rate"], "net": num(t["net"]), "tax": num(t["tax"])} for t in inv.tax_breakdown()],
        },
        "items": [item(n, i) for n, i in enumerate(inv.items, 1)],
        "expectedFindings": findings,
    }


# --------------------------------------------------------------------------- Ablauf

def main() -> None:
    if OUT.exists():
        shutil.rmtree(OUT)
    OUT.mkdir(parents=True)
    tmp = OUT / "_tmp"
    tmp.mkdir()
    invoices = build()
    by_id = {i.id: i for i in invoices}

    for inv in invoices:
        rng = random.Random(inv.id)
        if inv.duplicate_of:
            src = by_id[inv.duplicate_of]
            inv.items, inv.supplier = src.items, src.supplier
            inv.delivery_date = src.delivery_date
        if inv.copy_of_file:
            target = OUT / f"{inv.id}.pdf"
            shutil.copyfile(OUT / f"{inv.duplicate_of}.pdf", target)
        elif inv.fmt in ("TEXT_PDF", "ZUGFERD_PDF"):
            target = OUT / f"{inv.id}.pdf"
            render_invoice_pdf(inv, target)
            assign_source_pages(inv, target)
            if inv.fmt == "ZUGFERD_PDF":
                xml = cii_xml(inv, inv.zugferd_level)
                (tmp / f"{inv.id}.xml").write_bytes(xml)
                pdf = facturx.generate_from_binary(target.read_bytes(), xml, flavor="factur-x",
                                                   level=inv.zugferd_level, check_xsd=True)
                target.write_bytes(pdf)
        elif inv.fmt == "SCANNED_PDF":
            src = tmp / f"{inv.id}.pdf"
            render_invoice_pdf(inv, src)
            assign_source_pages(inv, src)
            pages = [scanify(p, rng) for p in rasterize(src, 150)]
            target = OUT / f"{inv.id}.pdf"
            images_to_pdf(pages, target, 150)
        elif inv.fmt in ("PHOTO_JPG", "RECEIPT_PHOTO_JPG"):
            src = tmp / f"{inv.id}.pdf"
            (render_receipt_pdf if inv.fmt == "RECEIPT_PHOTO_JPG" else render_invoice_pdf)(inv, src)
            for i in inv.items:
                i.source_page = 1
            dpi = 220 if inv.fmt == "RECEIPT_PHOTO_JPG" else 130
            img = rasterize(src, dpi)[0]
            bg = (60, 64, 70) if inv.fmt == "RECEIPT_PHOTO_JPG" else (92, 70, 52)
            target = OUT / f"{inv.id}.jpg"
            photoify(img, rng, bg).save(target, "JPEG", quality=74)
        else:
            raise ValueError(inv.fmt)

        if inv.copy_of_file:
            src = by_id[inv.duplicate_of]
            inv.items = src.items
        sha = hashlib.sha256(target.read_bytes()).hexdigest()
        data = expected(inv, target.name, sha)
        (OUT / f"{inv.id}.expected.json").write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        print(f"{target.name:45s} {len(inv.items):3d} Pos.  brutto {data['invoice']['totalGross']:>9}")

    shutil.rmtree(tmp)


if __name__ == "__main__":
    main()
