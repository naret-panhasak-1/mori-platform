/// The happy-path stages the customer sees while an order is prepared.
const orderSteps = <String>['PAID', 'ACCEPTED', 'PREPARING', 'READY', 'COMPLETED'];

/// Index of [status] in [orderSteps], or -1 when the order is not (or no longer) on that path.
int orderStepIndex(String status) => orderSteps.indexOf(status);

/// Translation key for the headline shown for each status.
String orderStatusKey(String status) {
  switch (status) {
    case 'PENDING_PAYMENT':
      return 'statusPendingPayment';
    case 'PAID':
      return 'statusPaid';
    case 'ACCEPTED':
      return 'statusAccepted';
    case 'PREPARING':
      return 'statusPreparing';
    case 'READY':
      return 'statusReady';
    case 'COMPLETED':
      return 'statusCompleted';
    case 'CANCELLED':
      return 'statusCancelled';
    case 'REFUNDED':
      return 'statusRefunded';
    default:
      return 'statusPaid';
  }
}
