//! Small, allocation-conscious parsers for *visible* network metadata.
//! This crate never decrypts TLS or inspects application payloads.

/// Extract a queried domain from a DNS wire-format packet.
/// Returns `None` for responses, truncated/malformed packets, compression pointers,
/// non-IN queries, and packets without a single question. Never panics on input.
pub fn dns_query_name(packet: &[u8]) -> Option<String> {
    if packet.len() < 12 { return None; }
    let flags = u16::from_be_bytes([packet[2], packet[3]]);
    let qd = u16::from_be_bytes([packet[4], packet[5]]);
    if flags & 0x8000 != 0 || qd != 1 { return None; }
    let mut pos = 12;
    let mut labels = Vec::new();
    loop {
        let len = *packet.get(pos)? as usize;
        pos += 1;
        if len == 0 { break; }
        // DNS compression and reserved label encodings are intentionally rejected.
        if len > 63 || len & 0xc0 != 0 { return None; }
        let end = pos.checked_add(len)?;
        let bytes = packet.get(pos..end)?;
        if !bytes.iter().all(|b| b.is_ascii_alphanumeric() || *b == b'-' || *b == b'_') { return None; }
        labels.push(std::str::from_utf8(bytes).ok()?.to_ascii_lowercase());
        pos = end;
        if labels.len() > 127 { return None; }
    }
    if labels.is_empty() { return None; }
    let tail = packet.get(pos..pos.checked_add(4)?)?;
    let qtype = u16::from_be_bytes([tail[0], tail[1]]);
    let qclass = u16::from_be_bytes([tail[2], tail[3]]);
    if qclass != 1 || !matches!(qtype, 1 | 28 | 5 | 15 | 16 | 33 | 65) { return None; }
    Some(labels.join("."))
}

/// Extract the TLS Server Name Indication from a complete ClientHello record.
/// SNI is not guaranteed to be present (for example with ECH), and this does not
/// reveal the encrypted HTTP request path or its contents.
pub fn tls_client_hello_sni(record: &[u8]) -> Option<String> {
    if record.len() < 9 || record[0] != 22 || record[1] != 3 { return None; }
    let record_len = u16::from_be_bytes([record[3], record[4]]) as usize;
    if record_len + 5 > record.len() || record[5] != 1 { return None; }
    let hello_len = ((record[6] as usize) << 16) | ((record[7] as usize) << 8) | record[8] as usize;
    let end = 9usize.checked_add(hello_len)?;
    if end > record.len() || hello_len < 34 { return None; }
    let mut p = 9 + 2 + 32;
    let sid = *record.get(p)? as usize; p = p.checked_add(1 + sid)?;
    let cs_len = u16::from_be_bytes([*record.get(p)?, *record.get(p + 1)?]) as usize; p = p.checked_add(2 + cs_len)?;
    let comp_len = *record.get(p)? as usize; p = p.checked_add(1 + comp_len)?;
    let ext_len = u16::from_be_bytes([*record.get(p)?, *record.get(p + 1)?]) as usize; p += 2;
    let ext_end = p.checked_add(ext_len)?;
    if ext_end > end { return None; }
    while p.checked_add(4)? <= ext_end {
        let kind = u16::from_be_bytes([record[p], record[p + 1]]);
        let len = u16::from_be_bytes([record[p + 2], record[p + 3]]) as usize; p += 4;
        let next = p.checked_add(len)?;
        if next > ext_end { return None; }
        if kind == 0 {
            if len < 5 { return None; }
            let list_len = u16::from_be_bytes([record[p], record[p + 1]]) as usize;
            let name_type = record[p + 2];
            let name_len = u16::from_be_bytes([record[p + 3], record[p + 4]]) as usize;
            if list_len + 2 != len || name_type != 0 || name_len + 5 > len { return None; }
            let name = std::str::from_utf8(&record[p + 5..p + 5 + name_len]).ok()?;
            if name.is_empty() || !name.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'.' || b == b'-') { return None; }
            return Some(name.to_ascii_lowercase());
        }
        p = next;
    }
    None
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn parses_dns_question_and_rejects_malformed_input() {
        let mut p = vec![0,1,1,0,0,1,0,0,0,0,0,0];
        p.extend([3,b'W',b'W',b'W',6,b'G',b'o',b'o',b'g',b'l',b'e',3,b'C',b'o',b'm',0,0,1,0,1]);
        assert_eq!(dns_query_name(&p).as_deref(), Some("www.google.com"));
        assert_eq!(dns_query_name(&p[..15]), None);
        p[2] = 0x80;
        assert_eq!(dns_query_name(&p), None);
    }
    #[test]
    fn tls_parser_fails_closed() {
        assert_eq!(tls_client_hello_sni(&[]), None);
        assert_eq!(tls_client_hello_sni(&[22,3,3,0,4,1,0,0,0]), None);
    }
}
