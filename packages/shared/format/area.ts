/** Square feet as shown everywhere: "850.00" gives "850.00 sq.ft". The area is a decimal string, never a float (BR-3). */
export function formatArea(area: string): string {
  return `${area} sq.ft`;
}
